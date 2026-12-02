package com.quanlynhakhoa.service.dieutri;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.dieutri.BaoMatKeHoachDieuTriDao;
import com.quanlynhakhoa.dao.dieutri.KeHoachDieuTriDao;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.JdbcAuthService.ConnectionSource;
import com.quanlynhakhoa.security.JdbcSessionVerifier;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import java.sql.Connection;
import java.math.BigDecimal;
import java.util.Map;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public final class KeHoachDieuTriService {
    private final DesktopSession session;
    private final ConnectionSource connections;
    private final KeHoachDieuTriDao plans = new KeHoachDieuTriDao();
    private final BaoMatKeHoachDieuTriDao security = new BaoMatKeHoachDieuTriDao();
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());

    public KeHoachDieuTriService(DesktopSession session) {
        this(session, TeamDevConnection::open);
    }

    KeHoachDieuTriService(DesktopSession session, ConnectionSource connections) {
        if (session == null) throw new IllegalArgumentException("Cần phiên đăng nhập.");
        this.session = session;
        this.connections = connections;
    }

    public boolean coQuyenSua() {
        return session.role() == VaiTroHeThong.DOCTOR && authorization.can(session, Quyen.MEDICAL_RECORD_UPDATE);
    }

    public List<Object[]> danhSach() throws SQLException {
        require(Quyen.MEDICAL_RECORD_READ);
        try (Connection con = connections.open()) {
            JdbcSessionVerifier.verify(con, session, false);
            return session.role() == VaiTroHeThong.DOCTOR
                    ? security.danhSachCuaBacSi(con, security.bacSiDangLamViec(con, session.accountId()))
                    : plans.danhSach(con);
        }
    }

    public List<Object[]> chiTiet(String planId) throws SQLException {
        require(Quyen.MEDICAL_RECORD_READ);
        String id = required(planId, "Mã kế hoạch", 10);
        try (Connection con = connections.open()) {
            JdbcSessionVerifier.verify(con, session, false);
            return session.role() == VaiTroHeThong.DOCTOR
                    ? security.chiTietCuaBacSi(con, id, security.bacSiDangLamViec(con, session.accountId()))
                    : plans.chiTiet(con, id);
        }
    }

    public void taoKeHoach(String planId, String chartId, String visitId, LocalDate date, String goal) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        String chart = required(chartId, "Mã hồ sơ", 10);
        String visit = optional(visitId, "Mã phiếu khám", 10);
        String target = required(goal, "Mục tiêu", 300);
        requireRecordedDate(date);
        write((con, doctor) -> {
            String eligibleVisit = security.layPhieuKhamLapKeHoach(con, chart, visit, doctor, date);
            plans.taoKeHoach(con, session.accountId(), id, chart, eligibleVisit, date, target);
        });
    }

    public void themBuoc(String planId, String serviceId, String tooth, LocalDate planned, String note) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        String service = required(serviceId, "Mã dịch vụ", 10);
        String location = required(tooth, "Vị trí răng", 50);
        String comment = optional(note, "Ghi chú", 300);
        requirePlannedDate(planned);
        write((con, doctor) -> {
            security.requireOwnedPlan(con, id, doctor);
            plans.themChiTiet(con, session.accountId(), id, service, location, planned, comment);
        });
    }

    public void dongYDieuTri(String planId, Map<Integer, BigDecimal> quotedPrices) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        Map<Integer, BigDecimal> prices = Map.copyOf(quotedPrices);
        if (prices.isEmpty()) throw new IllegalArgumentException("Cần ít nhất một hạng mục chờ đồng ý.");
        write((con, doctor) -> {
            security.requireOwnedPlan(con, id, doctor);
            plans.dongYDieuTri(con, session.accountId(), id, prices);
        });
    }

    public void tuChoiDieuTri(String planId, String reason) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        String explanation = required(reason, "Lý do từ chối", 300);
        write((con, doctor) -> {
            security.requireOwnedPlan(con, id, doctor);
            plans.tuChoiDieuTri(con, session.accountId(), id, explanation);
        });
    }

    public void doiNgayDuKien(int detailId, LocalDate planned) throws SQLException {
        requireDoctor();
        requireDetail(detailId);
        requirePlannedDate(planned);
        write((con, doctor) -> {
            security.requireOwnedStep(con, detailId, doctor);
            plans.doiNgayDuKien(con, session.accountId(), detailId, planned);
        });
    }

    public void hoanThanhBuoc(int detailId, LocalDate actual, String result) throws SQLException {
        requireDoctor();
        requireDetail(detailId);
        requireRecordedDate(actual);
        String outcome = required(result, "Kết quả", 500);
        write((con, doctor) -> {
            security.requireOwnedStep(con, detailId, doctor);
            plans.hoanThanhBuoc(con, session.accountId(), detailId, actual, outcome);
        });
    }

    public void huyBuoc(int detailId, String reason) throws SQLException {
        requireDoctor();
        requireDetail(detailId);
        String explanation = required(reason, "Lý do hủy", 300);
        write((con, doctor) -> {
            security.requireOwnedStep(con, detailId, doctor);
            plans.huyBuoc(con, session.accountId(), detailId, explanation);
        });
    }

    public void hoanThanhKeHoach(String planId) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        write((con, doctor) -> {
            security.requireOwnedPlan(con, id, doctor);
            plans.hoanThanhKeHoach(con, session.accountId(), id);
        });
    }

    public void huyKeHoach(String planId, String reason) throws SQLException {
        requireDoctor();
        String id = required(planId, "Mã kế hoạch", 10);
        String explanation = required(reason, "Lý do hủy", 300);
        write((con, doctor) -> {
            security.requireOwnedPlan(con, id, doctor);
            plans.huyKeHoach(con, session.accountId(), id, explanation);
        });
    }

    @FunctionalInterface
    private interface Write {
        void run(Connection con, String doctor) throws SQLException;
    }

    private void write(Write operation) throws SQLException {
        try (Connection con = connections.open()) {
            con.setAutoCommit(false);
            try {
                JdbcSessionVerifier.verify(con, session, true);
                String doctor = security.bacSiDangLamViec(con, session.accountId());
                operation.run(con, doctor);
                requireDoctor();
                con.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    con.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    private void requireDoctor() {
        if (!coQuyenSua()) throw new AccessDeniedException();
    }

    private void require(Quyen permission) {
        if (!authorization.can(session, permission)) throw new AccessDeniedException();
    }

    private static String optional(String value, String name, int max) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > max) {
            throw new IllegalArgumentException(name + " tối đa " + max + " ký tự.");
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private static String required(String value, String name, int max) {
        String normalized = optional(value, name, max);
        if (normalized == null) throw new IllegalArgumentException("Nhập " + name.toLowerCase(java.util.Locale.ROOT) + ".");
        return normalized;
    }

    private static void requireRecordedDate(LocalDate date) {
        if (date == null || date.getYear() < 1 || date.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Chọn ngày hợp lệ, không sau ngày hôm nay.");
        }
    }

    private static void requirePlannedDate(LocalDate date) {
        if (date == null || date.isBefore(LocalDate.now()) || date.getYear() > 9999) {
            throw new IllegalArgumentException("Ngày dự kiến phải từ hôm nay trở đi.");
        }
    }

    private static void requireDetail(int detailId) {
        if (detailId <= 0) throw new IllegalArgumentException("Chọn hạng mục điều trị.");
    }
}
