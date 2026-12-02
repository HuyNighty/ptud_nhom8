package com.quanlynhakhoa.service.nhansu;

import com.quanlynhakhoa.dao.nhanvien.HoSoNhanVienDao;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import com.quanlynhakhoa.model.nhanvien.YeuCauTaoNhanVien;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.service.nhanvien.DanhSachNhanVienService;
import com.quanlynhakhoa.service.nhanvien.TaoNhanVienService;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;

public final class HoSoNhanVienService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Quyen MANAGE = Quyen.WORKFORCE_MANAGE;
    private final DesktopSession session;
    private final DanhSachNhanVienService.ConnectionProvider connections;
    private final AuthorizationService auth = new AuthorizationService(new RolePermissionPolicy());
    private final HoSoNhanVienDao dao = new HoSoNhanVienDao();

    public HoSoNhanVienService(DesktopSession session, DanhSachNhanVienService.ConnectionProvider connections) {
        this.session = session;
        this.connections = connections;
    }

    public YeuCauTaoNhanVien profile(String employee) throws SQLException {
        auth.require(session, MANAGE);
        try (var c = connections.open()) {
            var row = dao.profile(c, key(employee), false);
            auth.require(session, MANAGE);
            return row;
        }
    }

    public void update(YeuCauTaoNhanVien form, YeuCauTaoNhanVien original) throws SQLException {
        auth.require(session, MANAGE);
        String employee = key(original.employeeId());
        try (var c = connections.open()) {
            GiaoDichNhanSu.write(c, auth, session, MANAGE, tx -> {
                var current = dao.profile(tx, employee, true);
                if (!current.equals(original)) {
                    throw new IllegalArgumentException("Hồ sơ đã được cập nhật. Mở lại để lấy dữ liệu mới.");
                }
                var request = TaoNhanVienService.validateEdit(new YeuCauTaoNhanVien(employee, form.fullName(),
                        form.phone(), current.jobTitle(), form.birthDate(), form.gender(), form.email(),
                        current.joinedAt(), form.specialty()));
                dao.update(tx, request);
                dao.audit(tx, session.accountId(), employee, "Cập nhật nhân viên", "Cập nhật thông tin hồ sơ");
            });
        } catch (SQLException e) {
            if (e.getErrorCode() == 2601 || e.getErrorCode() == 2627) {
                throw new IllegalArgumentException("Số điện thoại đã thuộc nhân viên khác.", e);
            }
            throw e;
        }
    }

    public void depart(String employee, String reason) throws SQLException {
        auth.require(session, MANAGE);
        String id = key(employee);
        String note = GiaoDichNhanSu.text(reason, 300, true, "Lý do nghỉ việc");
        try (var c = connections.open()) {
            GiaoDichNhanSu.write(c, auth, session, MANAGE, tx -> {
                dao.requireWorking(tx, id);
                var account = dao.linkedAccount(tx, id);
                if (account != null) {
                    auth.requireCurrent(session, Quyen.ACCOUNT_MANAGE, tx);
                    if (session.accountId().equals(account.id()) || VaiTroHeThong.SYSTEM_ADMIN.name().equals(account.role())) {
                        throw new IllegalArgumentException("Không thể thực hiện nghỉ việc cho chính mình hoặc quản trị hệ thống.");
                    }
                }
                LocalDateTime now = LocalDateTime.now(CLINIC_ZONE);
                var counts = dao.futureSchedule(tx, id, now);
                if (counts.assignments() > 0 || counts.appointments() > 0) {
                    throw new IllegalArgumentException("Còn " + counts.assignments() + " phân công và "
                            + counts.appointments() + " lịch hẹn chưa xử lý. Cần xếp lại trước khi hoàn tất nghỉ việc.");
                }
                dao.markDeparted(tx, id, now.toLocalDate());
                if (account != null) dao.disableAccount(tx, account.id(), id, note);
                dao.audit(tx, session.accountId(), id, "Hoàn tất nghỉ việc", note);
            });
        }
    }

    private static String key(String employee) {
        if (employee == null || employee.isBlank() || employee.length() > 10) {
            throw new IllegalArgumentException("Chọn hồ sơ nhân viên.");
        }
        return employee;
    }
}
