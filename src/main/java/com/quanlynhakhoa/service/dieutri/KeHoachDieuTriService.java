package com.quanlynhakhoa.service.dieutri;

import com.quanlynhakhoa.config.ConnectionProvider;
import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.dieutri.BaoMatKeHoachDieuTriDao;
import com.quanlynhakhoa.dao.dieutri.HoTroSqlKeHoachDieuTri;
import com.quanlynhakhoa.dao.dieutri.KeHoachDieuTriDao;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Business boundary for treatment plans; doctors can access only plans they own. */
public final class KeHoachDieuTriService {
    private static final int MAX_GOAL_LENGTH = 300;
    private static final int MAX_TOOTH_LENGTH = 50;
    private static final int MAX_NOTE_LENGTH = 300;
    private static final int MAX_RESULT_LENGTH = 500;

    private final DesktopSession session;
    private final ConnectionProvider connections;
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());
    private final KeHoachDieuTriDao dao = new KeHoachDieuTriDao();
    private final BaoMatKeHoachDieuTriDao securityDao = new BaoMatKeHoachDieuTriDao();

    public KeHoachDieuTriService(DesktopSession session) {
        this(session, TeamDevConnection::open);
    }

    /** Connection injection keeps authorization and validation tests isolated from a real database. */
    public KeHoachDieuTriService(DesktopSession session, ConnectionProvider connections) {
        if (session == null) throw new IllegalArgumentException("Cần phiên đăng nhập.");
        if (connections == null) throw new IllegalArgumentException("Cần bộ cung cấp kết nối.");
        this.session = session;
        this.connections = connections;
    }

    public List<Object[]> danhSach() throws SQLException {
        requireReadAccess();
        return read(con -> {
            if (session.role() == VaiTroHeThong.SYSTEM_ADMIN) return dao.danhSach(con);
            String doctorId = HoTroSqlKeHoachDieuTri.layMaNhanVien(con, session.accountId());
            return securityDao.danhSachCuaBacSi(con, doctorId);
        });
    }

    public List<Object[]> chiTiet(String planId) throws SQLException {
        requireReadAccess();
        String id = code(planId, "Mã kế hoạch");
        return read(con -> {
            if (session.role() == VaiTroHeThong.SYSTEM_ADMIN) return dao.chiTiet(con, id);
            String doctorId = HoTroSqlKeHoachDieuTri.layMaNhanVien(con, session.accountId());
            securityDao.requireOwnedPlan(con, id, doctorId);
            return securityDao.chiTietCuaBacSi(con, id, doctorId);
        });
    }

    public void taoKeHoach(String planId, String chartId, String visitId, LocalDate date, String goal) throws SQLException {
        requireDoctorWriteAccess();
        String id = code(planId, "Mã kế hoạch");
        String chart = code(chartId, "Mã hồ sơ bệnh án");
        String visit = optionalCode(visitId, "Mã phiếu khám");
        if (date == null) throw new IllegalArgumentException("Ngày lập kế hoạch bắt buộc.");
        String cleanGoal = required(goal, MAX_GOAL_LENGTH, "Mục tiêu");
        write((con, doctorId) -> {
            securityDao.requireDoctorOwnsChart(con, chart, visit, doctorId);
            dao.taoKeHoach(con, session.accountId(), id, chart, visit, date, cleanGoal);
        });
    }

    public void themBuoc(String planId, String serviceId, String tooth, LocalDate planned, String note) throws SQLException {
        requireDoctorWriteAccess();
        String id = code(planId, "Mã kế hoạch");
        String service = code(serviceId, "Mã dịch vụ");
        String toothPosition = required(tooth, MAX_TOOTH_LENGTH, "Vị trí răng");
        if (planned == null) throw new IllegalArgumentException("Ngày dự kiến điều trị bắt buộc.");
        String cleanNote = optional(note, MAX_NOTE_LENGTH, "Ghi chú");
        write((con, doctorId) -> {
            securityDao.requireOwnedPlan(con, id, doctorId);
            dao.themChiTiet(con, session.accountId(), id, service, toothPosition, planned, cleanNote);
        });
    }

    public void hoanThanhBuoc(int detailId, LocalDate actual, String result) throws SQLException {
        requireDoctorWriteAccess();
        if (detailId <= 0) throw new IllegalArgumentException("Mã bước điều trị không hợp lệ.");
        if (actual == null || actual.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Ngày thực hiện phải có và không được ở tương lai.");
        }
        String cleanResult = required(result, MAX_RESULT_LENGTH, "Kết quả thực hiện");
        write((con, doctorId) -> {
            securityDao.requireOwnedStep(con, detailId, doctorId);
            dao.hoanThanhBuoc(con, session.accountId(), detailId, actual, cleanResult);
        });
    }

    public void huyBuoc(int detailId, String reason) throws SQLException {
        requireDoctorWriteAccess();
        if (detailId <= 0) throw new IllegalArgumentException("Mã bước điều trị không hợp lệ.");
        String cleanReason = required(reason, MAX_NOTE_LENGTH, "Lý do hủy bước");
        write((con, doctorId) -> {
            securityDao.requireOwnedStep(con, detailId, doctorId);
            dao.huyBuoc(con, session.accountId(), detailId, cleanReason);
        });
    }

    public void hoanThanhKeHoach(String planId) throws SQLException {
        requireDoctorWriteAccess();
        String id = code(planId, "Mã kế hoạch");
        write((con, doctorId) -> {
            securityDao.requireOwnedPlan(con, id, doctorId);
            dao.hoanThanhKeHoach(con, session.accountId(), id);
        });
    }

    public void huyKeHoach(String planId, String reason) throws SQLException {
        requireDoctorWriteAccess();
        String id = code(planId, "Mã kế hoạch");
        String cleanReason = required(reason, MAX_NOTE_LENGTH, "Lý do hủy kế hoạch");
        write((con, doctorId) -> {
            securityDao.requireOwnedPlan(con, id, doctorId);
            dao.huyKeHoach(con, session.accountId(), id, cleanReason);
        });
    }

    private void requireReadAccess() {
        boolean supportedRole = session.role() == VaiTroHeThong.DOCTOR || session.role() == VaiTroHeThong.SYSTEM_ADMIN;
        if (!supportedRole || !authorization.can(session, Quyen.MEDICAL_RECORD_READ)) throw new AccessDeniedException();
    }

    private void requireDoctorWriteAccess() {
        if (session.role() != VaiTroHeThong.DOCTOR
                || !authorization.can(session, Quyen.MEDICAL_RECORD_UPDATE)) throw new AccessDeniedException();
    }

    private <T> T read(SqlRead<T> action) throws SQLException {
        try (Connection con = connections.open()) {
            authorization.requireCurrent(session, Quyen.MEDICAL_RECORD_READ, con);
            return action.run(con);
        }
    }

    private void write(SqlWrite action) throws SQLException {
        try (Connection con = connections.open()) {
            con.setAutoCommit(false);
            try {
                authorization.requireCurrent(session, Quyen.MEDICAL_RECORD_UPDATE, con);
                String doctorId = HoTroSqlKeHoachDieuTri.layMaNhanVien(con, session.accountId());
                action.run(con, doctorId);
                con.commit();
            } catch (SQLException | RuntimeException error) {
                try {
                    con.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    private static String code(String value, String label) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9_-]{1,10}")) {
            throw new IllegalArgumentException(label + " bắt buộc, tối đa 10 ký tự A-Z, 0-9, _ hoặc -.");
        }
        return normalized;
    }

    private static String optionalCode(String value, String label) {
        if (value == null || value.isBlank()) return null;
        return code(value, label);
    }

    private static String required(String value, int max, String label) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.isEmpty() || normalized.length() > max) {
            throw new IllegalArgumentException(label + " bắt buộc và tối đa " + max + " ký tự.");
        }
        return normalized;
    }

    private static String optional(String value, int max, String label) {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() > max) throw new IllegalArgumentException(label + " tối đa " + max + " ký tự.");
        return normalized.isEmpty() ? null : normalized;
    }

    @FunctionalInterface private interface SqlRead<T> { T run(Connection con) throws SQLException; }
    @FunctionalInterface private interface SqlWrite { void run(Connection con, String doctorId) throws SQLException; }
}
