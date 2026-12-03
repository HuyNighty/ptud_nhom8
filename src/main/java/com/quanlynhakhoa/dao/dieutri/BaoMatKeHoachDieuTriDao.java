package com.quanlynhakhoa.dao.dieutri;

import com.quanlynhakhoa.security.AccessDeniedException;
import java.sql.Connection;
import java.sql.Date;
import java.time.LocalDate;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** SQL-side restrictions for doctor-owned treatment plans. No inventory dependencies. */
public final class BaoMatKeHoachDieuTriDao {
    public List<Object[]> danhSachCuaBacSi(Connection con, String doctorId) throws SQLException {
        String sql = "SELECT TOP (300) k.maKeHoach,k.maHoSo,b.maBenhNhan,b.hoTen,"
                + "k.maPhieuKham,k.ngayLap,k.mucTieu,k.trangThai,nv.hoTen "
                + "FROM dbo.KeHoachDieuTri k JOIN dbo.HoSoBenhAn h ON h.maHoSo=k.maHoSo "
                + "JOIN dbo.BenhNhan b ON b.maBenhNhan=h.maBenhNhan "
                + "JOIN dbo.NhanVien nv ON nv.maNhanVien=k.maNhanVien "
                + "WHERE k.maNhanVien=? ORDER BY k.ngayLap DESC,k.maKeHoach DESC";
        return rows(con, sql, 9, doctorId);
    }

    public List<Object[]> chiTietCuaBacSi(Connection con, String planId, String doctorId) throws SQLException {
        String sql = "SELECT d.maChiTiet,d.maDichVu,v.tenDichVu,d.viTriRang,d.ngayDuKien,"
                + "d.ngayThucHien,d.ketQua,d.trangThai,nv.hoTen,d.ghiChu,d.donGiaChot,"
                + "CASE WHEN d.trangThai='CHO_DONG_Y' THEN v.donGia END "
                + "FROM dbo.ChiTietDieuTri d JOIN dbo.KeHoachDieuTri k ON k.maKeHoach=d.maKeHoach "
                + "JOIN dbo.DichVu v ON v.maDichVu=d.maDichVu "
                + "LEFT JOIN dbo.NhanVien nv ON nv.maNhanVien=d.maNhanVienThucHien "
                + "WHERE d.maKeHoach=? AND k.maNhanVien=? ORDER BY d.ngayDuKien,d.maChiTiet";
        return rows(con, sql, 12, planId, doctorId);
    }

    public String bacSiDangLamViec(Connection con, String accountId) throws SQLException {
        String sql = "SELECT nv.maNhanVien FROM dbo.TaiKhoan tk "
                + "JOIN dbo.NhanVien nv ON nv.maNhanVien=tk.maNhanVien "
                + "WHERE tk.maTaiKhoan=? AND tk.trangThai='HOAT_DONG' AND tk.vaiTro='DOCTOR' "
                + "AND tk.phaiDoiMatKhau=0 AND nv.trangThai='DANG_LAM_VIEC' AND nv.chucDanh='BS'";
        List<Object[]> doctors = rows(con, sql, 1, accountId);
        if (doctors.isEmpty()) throw new AccessDeniedException();
        return (String) doctors.getFirst()[0];
    }

    public String layPhieuKhamLapKeHoach(Connection con, String chartId, String visitId,
                                       String doctorId, LocalDate date) throws SQLException {
        String sql = """
                SELECT TOP (1) p.maPhieuKham
                FROM dbo.HoSoBenhAn h WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.PhieuKham p WITH (UPDLOCK, HOLDLOCK)
                    ON p.maHoSo=h.maHoSo AND p.maBenhNhan=h.maBenhNhan
                WHERE h.maHoSo=? AND p.maNhanVien=? AND p.trangThai IN ('DANG_KHAM','DA_KET_LUAN')
                    AND LEN(LTRIM(RTRIM(p.chanDoan)))>0 AND CAST(p.thoiGianTiepNhan AS date)<=?
                    AND (? IS NULL OR p.maPhieuKham=?)
                ORDER BY p.thoiGianTiepNhan DESC,p.maPhieuKham DESC
                """;
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, chartId);
            stmt.setString(2, doctorId);
            stmt.setDate(3, Date.valueOf(date));
            stmt.setString(4, visitId);
            stmt.setString(5, visitId);
            stmt.setQueryTimeout(10);
            try (ResultSet result = stmt.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalArgumentException("Cần phiếu khám có chẩn đoán của bác sĩ phụ trách hồ sơ.");
                }
                return result.getString(1);
            }
        }
    }

    public String benhNhanTaiKham(Connection con, String planId, String doctorId) throws SQLException {
        String sql = """
                SELECT h.maBenhNhan
                FROM dbo.KeHoachDieuTri k WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.HoSoBenhAn h ON h.maHoSo=k.maHoSo
                WHERE k.maKeHoach=? AND k.maNhanVien=? AND k.trangThai='DANG_THUC_HIEN'
                """;
        List<Object[]> patients = rows(con, sql, 1, planId, doctorId);
        if (patients.isEmpty()) throw new IllegalArgumentException("Chọn kế hoạch đang điều trị của bác sĩ.");
        return (String) patients.getFirst()[0];
    }

    public void requireOwnedPlan(Connection con, String planId, String doctorId) throws SQLException {
        String sql = "SELECT 1 FROM dbo.KeHoachDieuTri WITH (UPDLOCK, HOLDLOCK) "
                + "WHERE maKeHoach=? AND maNhanVien=?";
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, planId);
            stmt.setString(2, doctorId);
            stmt.setQueryTimeout(10);
            try (ResultSet result = stmt.executeQuery()) {
                if (!result.next()) throw new AccessDeniedException();
            }
        }
    }

    public void requireOwnedStep(Connection con, int detailId, String doctorId) throws SQLException {
        String sql = "SELECT 1 FROM dbo.KeHoachDieuTri k WITH (UPDLOCK, HOLDLOCK) "
                + "JOIN dbo.ChiTietDieuTri d ON d.maKeHoach=k.maKeHoach "
                + "WHERE d.maChiTiet=? AND k.maNhanVien=?";
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setInt(1, detailId);
            stmt.setString(2, doctorId);
            stmt.setQueryTimeout(10);
            try (ResultSet result = stmt.executeQuery()) {
                if (!result.next()) throw new AccessDeniedException();
            }
        }
    }

    private static List<Object[]> rows(Connection con, String sql, int columns, String... args)
            throws SQLException {
        List<Object[]> data = new ArrayList<>();
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) stmt.setString(i + 1, args[i]);
            stmt.setQueryTimeout(10);
            try (ResultSet result = stmt.executeQuery()) {
                while (result.next()) {
                    Object[] row = new Object[columns];
                    for (int i = 0; i < columns; i++) row[i] = result.getObject(i + 1);
                    data.add(row);
                }
            }
        }
        return data;
    }

    public void requireDoctorOwnsChart(Connection con, String chart, String visit, String doctorId) {
    }
}
