package com.quanlynhakhoa.dao.nhanvien;

import com.quanlynhakhoa.model.nhanvien.YeuCauTaoNhanVien;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class HoSoNhanVienDao {
    public record Account(String id, String role) {}
    public record ScheduleCounts(long assignments, long appointments) {}

    public YeuCauTaoNhanVien profile(Connection c, String id, boolean forUpdate) throws SQLException {
        String lock = forUpdate ? " WITH (UPDLOCK,HOLDLOCK)" : "";
        try (var p = query(c, """
                SELECT maNhanVien,hoTen,soDienThoai,chucDanh,ngaySinh,gioiTinh,email,ngayVaoLam,chuyenMon
                FROM dbo.NhanVien
                """ + lock + " WHERE maNhanVien=?")) {
            p.setString(1, id);
            try (var r = p.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Không tìm thấy nhân viên.");
                return new YeuCauTaoNhanVien(r.getString(1), r.getNString(2), r.getString(3), r.getString(4),
                        day(r.getDate(5)), r.getString(6), r.getString(7), day(r.getDate(8)), r.getNString(9));
            }
        }
    }

    public void update(Connection c, YeuCauTaoNhanVien row) throws SQLException {
        try (var p = query(c, """
                UPDATE dbo.NhanVien SET hoTen=?, soDienThoai=?, ngaySinh=?, gioiTinh=?, email=?, chuyenMon=?
                WHERE maNhanVien=?
                """)) {
            p.setNString(1, row.fullName());
            p.setString(2, row.phone());
            if (row.birthDate() == null) p.setNull(3, Types.DATE);
            else p.setDate(3, Date.valueOf(row.birthDate()));
            p.setString(4, row.gender());
            p.setString(5, row.email());
            p.setNString(6, row.specialty());
            p.setString(7, row.employeeId());
            requireOne(p, "Hồ sơ nhân viên đã thay đổi. Hãy tải lại.");
        }
    }

    public void requireWorking(Connection c, String id) throws SQLException {
        try (var p = query(c, "SELECT trangThai FROM dbo.NhanVien WITH (UPDLOCK,HOLDLOCK) WHERE maNhanVien=?")) {
            p.setString(1, id);
            try (var r = p.executeQuery()) {
                if (!r.next() || !"DANG_LAM_VIEC".equals(r.getString(1))) {
                    throw new IllegalArgumentException("Chỉ xử lý nghỉ việc cho nhân viên đang làm việc.");
                }
            }
        }
    }

    public Account linkedAccount(Connection c, String employee) throws SQLException {
        try (var p = query(c, """
                SELECT maTaiKhoan,vaiTro FROM dbo.TaiKhoan WITH (UPDLOCK,HOLDLOCK) WHERE maNhanVien=?
                """)) {
            p.setString(1, employee);
            try (var r = p.executeQuery()) {
                return r.next() ? new Account(r.getString(1), r.getString(2)) : null;
            }
        }
    }

    public ScheduleCounts futureSchedule(Connection c, String employee, LocalDateTime now) throws SQLException {
        String sql = """
                SELECT
                    (SELECT COUNT_BIG(*) FROM dbo.PhanCong p WITH (UPDLOCK,HOLDLOCK)
                       JOIN dbo.CaLamViec ca WITH (HOLDLOCK) ON ca.maCa=p.maCa
                       WHERE p.maNhanVien=? AND p.trangThai IN ('CHO_HIEU_LUC','DANG_THUC_HIEN')
                         AND p.ngayLam>=? AND (p.ngayLam>? OR ca.gioKetThuc>CAST(? AS time(0)))),
                    (SELECT COUNT_BIG(*) FROM dbo.LichHen h WITH (UPDLOCK,HOLDLOCK)
                       WHERE h.maNhanVien=? AND h.thoiGianHen>=?
                         AND h.trangThai IN ('CHO_XAC_NHAN','DA_XAC_NHAN','DA_DEN'))
                """;
        try (var p = query(c, sql)) {
            var date = Date.valueOf(now.toLocalDate());
            p.setString(1, employee);
            p.setDate(2, date);
            p.setDate(3, date);
            p.setTime(4, java.sql.Time.valueOf(now.toLocalTime()));
            p.setString(5, employee);
            p.setTimestamp(6, Timestamp.valueOf(now));
            try (var r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("Không kiểm tra được lịch của nhân viên.");
                return new ScheduleCounts(r.getLong(1), r.getLong(2));
            }
        }
    }

    public void markDeparted(Connection c, String employee, LocalDate today) throws SQLException {
        try (var p = query(c, """
                UPDATE dbo.NhanVien SET trangThai='NGHI_VIEC', ngayNghiViec=?
                WHERE maNhanVien=? AND trangThai='DANG_LAM_VIEC'
                """)) {
            p.setDate(1, Date.valueOf(today));
            p.setString(2, employee);
            requireOne(p, "Trạng thái nhân viên đã thay đổi. Hãy tải lại.");
        }
    }

    public void disableAccount(Connection c, String account, String employee, String reason) throws SQLException {
        try (var p = query(c, """
                UPDATE dbo.TaiKhoan
                SET trangThai='VO_HIEU', voHieuLuc=SYSUTCDATETIME(), lyDoVoHieu=?, capNhatLuc=SYSUTCDATETIME(),
                    khoaLuc=NULL, khoaDen=NULL, nguonKhoa=NULL, lyDoKhoa=NULL
                WHERE maTaiKhoan=? AND maNhanVien=? AND trangThai IN ('HOAT_DONG','BI_KHOA') AND vaiTro<>'SYSTEM_ADMIN'
                """)) {
            p.setNString(1, reason);
            p.setString(2, account);
            p.setString(3, employee);
            if (p.executeUpdate() == 0) verifyDisabled(c, account, employee);
        }
    }

    private void verifyDisabled(Connection c, String account, String employee) throws SQLException {
        try (var p = query(c, "SELECT 1 FROM dbo.TaiKhoan WHERE maTaiKhoan=? AND maNhanVien=? AND trangThai='VO_HIEU'")) {
            p.setString(1, account);
            p.setString(2, employee);
            try (var r = p.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Tài khoản nhân viên đã thay đổi. Hãy tải lại.");
            }
        }
    }

    public void audit(Connection c, String actor, String employee, String action, String note) throws SQLException {
        try (var p = query(c, """
                INSERT INTO dbo.NhatKyThaoTac(loaiTacNhan,maTaiKhoan,chucNang,hanhDong,ketQua,doiTuong,maDoiTuong,noiDung)
                VALUES('ACCOUNT',?,N'NhanVien',?,'SUCCESS','NhanVien',?,?)
                """)) {
            p.setString(1, actor);
            p.setNString(2, action);
            p.setString(3, employee);
            p.setNString(4, note);
            if (p.executeUpdate() != 1) throw new SQLException("Không ghi được nhật ký nhân viên.");
        }
    }

    private static PreparedStatement query(Connection c, String sql) throws SQLException {
        var p = c.prepareStatement(sql);
        p.setQueryTimeout(12);
        return p;
    }

    private static LocalDate day(Date value) { return value == null ? null : value.toLocalDate(); }

    private static void requireOne(PreparedStatement statement, String message) throws SQLException {
        if (statement.executeUpdate() != 1) throw new IllegalArgumentException(message);
    }
}
