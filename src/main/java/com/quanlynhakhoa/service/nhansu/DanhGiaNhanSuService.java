package com.quanlynhakhoa.service.nhansu;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.lichlamviec.PhanCongDao;
import com.quanlynhakhoa.dao.nhansu.DanhGiaNhanSuDao;
import com.quanlynhakhoa.dao.nhansu.DanhGiaNhanSuDao.Score;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.model.lichlamviec.NhanVienChon;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.service.lichlamviec.PhanCongService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.time.YearMonth;
import java.time.ZoneId;

public final class DanhGiaNhanSuService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final List<String> CRITERIA = List.of(
            "Chuyên môn", "Thái độ", "Nội quy");

    public record Data(List<DanhGiaNhanSuDao.Row> rows, List<NhanVienChon> employees) {}

    private final DesktopSession session;
    private final PhanCongService.Connections connections;
    private final AuthorizationService auth = new AuthorizationService(new RolePermissionPolicy());
    private final DanhGiaNhanSuDao dao = new DanhGiaNhanSuDao();
    private final PhanCongDao employees = new PhanCongDao();

    public DanhGiaNhanSuService(DesktopSession session) {
        this(session, TeamDevConnection::open);
    }

    public DanhGiaNhanSuService(DesktopSession session, PhanCongService.Connections connections) {
        this.session = session;
        this.connections = connections;
    }

    public boolean isActive() { return session.isActive(); }
    public boolean canViewAll() { return auth.can(session, Quyen.WORKFORCE_READ); }
    public boolean canManage() { return auth.can(session, Quyen.WORKFORCE_MANAGE); }

    public Data list() throws SQLException {
        boolean management = canViewAll();
        requireRead(management);
        try (var c = connections.open()) {
            var rows = dao.list(c, session.accountId(), management);
            List<NhanVienChon> choices = List.of();
            if (canManage()) {
                String evaluator = employees.employeeForAccount(c, session.accountId());
                if (evaluator != null) {
                    choices = employees.employees(c, "").stream().filter(row -> !evaluator.equals(row.id())).toList();
                }
            }
            requireRead(management);
            return new Data(rows, choices);
        }
    }

    private void requireRead(boolean management) {
        auth.require(session, management ? Quyen.WORKFORCE_READ : Quyen.STAFF_REVIEW_SELF_READ);
    }

    public void save(String evaluationId, String employee, String period, List<Integer> points,
                     String comment, boolean submit) throws SQLException {
        save(evaluationId, employee, period, points, comment, submit, "NHAP");
    }

    public void reviseSent(String id, String period, List<Integer> points, String comment) throws SQLException {
        save(GiaoDichNhanSu.text(id, 10, true, "Mã đánh giá"), null, period, points, comment, true, "DA_GUI");
    }

    private void save(String evaluationId, String employee, String period, List<Integer> points,
                      String comment, boolean submit, String expectedState) throws SQLException {
        auth.require(session, Quyen.WORKFORCE_MANAGE);
        LocalDate today = LocalDate.now(CLINIC_ZONE);
        if (period == null || !periods(today).contains(period)) {
            throw new IllegalArgumentException("Chọn tháng hiện tại hoặc tháng trước nếu chưa tới ngày 10.");
        }
        List<Score> scores = scores(points);
        BigDecimal average = average(scores);
        String note = GiaoDichNhanSu.text(comment, 1000, false, "Nhận xét");
        boolean existing = evaluationId != null;
        String id = existing ? GiaoDichNhanSu.text(evaluationId, 10, true, "Mã đánh giá") : GiaoDichNhanSu.id();
        String state = submit ? "DA_GUI" : "NHAP";
        String subject = existing ? null : GiaoDichNhanSu.text(employee, 10, true, "Mã nhân viên");

        try (var c = connections.open()) {
            GiaoDichNhanSu.write(c, auth, session, Quyen.WORKFORCE_MANAGE, tx -> {
                if (existing) dao.update(tx, id, session.accountId(), period, today, average, note, state, expectedState);
                else dao.insert(tx, id, session.accountId(), subject, period, today, average, note, state);
                dao.replaceScores(tx, id, scores, existing);
            });
        } catch (SQLException e) {
            if (!existing && (e.getErrorCode() == 2601 || e.getErrorCode() == 2627)) {
                throw new IllegalArgumentException("Đã có đánh giá cho nhân viên và kỳ này. Hãy tải lại danh sách.", e);
            }
            throw e;
        }
    }

    public static List<String> periods() {
        return periods(LocalDate.now(CLINIC_ZONE));
    }

    public static List<String> periods(LocalDate today) {
        var current = YearMonth.from(today);
        if (today.getDayOfMonth() < 10) {
            return List.of(current.toString(), current.minusMonths(1).toString());
        }
        return List.of(current.toString());
    }

    public static BigDecimal calculateAverage(List<Integer> points) {
        return average(scores(points));
    }

    private static BigDecimal average(List<Score> scores) {
        int total = scores.stream().mapToInt(Score::points).sum();
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(scores.size()), 2, RoundingMode.HALF_UP);
    }

    private static List<Score> scores(List<Integer> points) {
        if (points == null || points.size() != CRITERIA.size()) {
            throw new IllegalArgumentException("Nhập đủ điểm cho ba tiêu chí.");
        }
        List<Score> scores = new ArrayList<>();
        for (int i = 0; i < CRITERIA.size(); i++) {
            String criterion = CRITERIA.get(i);
            Integer point = points.get(i);
            if (point == null || point < 1 || point > 5) {
                throw new IllegalArgumentException("Điểm tiêu chí “" + criterion + "” phải từ 1 đến 5.");
            }
            scores.add(new Score(i + 1, criterion, point));
        }
        return List.copyOf(scores);
    }
}
