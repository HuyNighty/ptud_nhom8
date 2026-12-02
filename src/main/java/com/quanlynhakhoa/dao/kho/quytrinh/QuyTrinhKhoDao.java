package com.quanlynhakhoa.dao.kho.quytrinh;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import java.sql.Connection;
import com.quanlynhakhoa.entity.PhieuNhapKho;
import com.quanlynhakhoa.entity.PhieuXuatKho;
import com.quanlynhakhoa.entity.ChiTietPhieuNhap;
import com.quanlynhakhoa.entity.ChiTietPhieuXuat;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** JDBC operations for receipt, issue and stocktake records. The service owns transactions. */
public final class QuyTrinhKhoDao {
    public List<Object[]> danhSachNhap() throws SQLException {
        return query("SELECT TOP (200) p.maPhieuNhap,p.ngayNhap,n.tenNhaCungCap,p.trangThai,d.maLo,d.soLuong,d.donGiaNhap "
                + "FROM dbo.PhieuNhapKho p LEFT JOIN dbo.NhaCungCap n ON n.maNhaCungCap=p.maNhaCungCap "
                + "LEFT JOIN dbo.ChiTietPhieuNhap d ON d.maPhieuNhap=p.maPhieuNhap ORDER BY p.ngayNhap DESC", 7);
    }

    public List<Object[]> danhSachXuat() throws SQLException {
        return query("SELECT TOP (200) p.maPhieuXuat,p.ngayXuat,p.boPhanNhan,p.nguoiNhan,p.maNhanVien,p.trangThai,d.maLo,d.soLuong "
                + "FROM dbo.PhieuXuatKho p LEFT JOIN dbo.ChiTietPhieuXuat d ON d.maPhieuXuat=p.maPhieuXuat "
                + "ORDER BY p.ngayXuat DESC", 8);
    }

    public List<Object[]> danhSachKiemKe() throws SQLException {
        return query("SELECT TOP (200) p.maPhieu,p.thoiGianTao,p.maTaiKhoanTao,p.lyDo,p.trangThai,d.maLo,d.soLuongHeThong,d.soLuongThucTe,p.loai "
                + "FROM dbo.PhieuDieuChinhKho p LEFT JOIN dbo.ChiTietDieuChinhKho d ON d.maPhieu=p.maPhieu "
                + "ORDER BY p.thoiGianTao DESC,p.maPhieu DESC", 9);
    }

    public List<Object[]> timPhieuXuatGoc(String maPhieu) throws SQLException {
        return query("""
                SELECT TOP (200) p.maPhieuXuat,p.ngayXuat,p.boPhanNhan
                FROM dbo.PhieuXuatKho p WHERE p.trangThai='HOAN_TAT' AND (?='' OR CHARINDEX(?,p.maPhieuXuat)>0)
                AND NOT EXISTS (SELECT 1 FROM dbo.TraNhaCungCap tr WHERE tr.maPhieuXuat=p.maPhieuXuat)
                ORDER BY p.ngayXuat DESC,p.maPhieuXuat DESC
                """, 3, maPhieu, maPhieu);
    }

    private static final String TONG_DA_TRA = """
            SELECT COALESCE(SUM(CONVERT(bigint,ct.soLuong)),0)
            FROM dbo.PhieuNhapKho pn
            JOIN dbo.ChiTietPhieuNhap ct ON ct.maPhieuNhap=pn.maPhieuNhap
            WHERE pn.loaiNhap='HOAN_TRA' AND pn.trangThai='HOAN_TAT'
              AND pn.maPhieuXuatGoc=d.maPhieuXuat AND ct.maLo=d.maLo
            """;
    private static final String MAT_HANG = """
            JOIN dbo.LoHang l ON l.maLo=d.maLo
            LEFT JOIN dbo.Thuoc t ON t.maThuoc=l.maThuoc
            LEFT JOIN dbo.VatTu v ON v.maVatTu=l.maVatTu
            """;

    public List<Object[]> loCoTheHoanTra(String maPhieuXuat) throws SQLException {
        return query("""
                SELECT d.maLo,l.soLo,COALESCE(l.maThuoc,l.maVatTu),COALESCE(t.tenThuoc,v.tenVatTu),
                       l.hanSuDung,d.soLuong,tra.daTra,d.soLuong-tra.daTra
                FROM dbo.ChiTietPhieuXuat d
                """ + MAT_HANG + " CROSS APPLY (" + TONG_DA_TRA + """
                ) tra(daTra) WHERE d.maPhieuXuat=?
                AND NOT EXISTS (SELECT 1 FROM dbo.TraNhaCungCap tr WHERE tr.maPhieuXuat=d.maPhieuXuat)
                ORDER BY d.maLo
                """, 8, maPhieuXuat);
    }

    public List<Object[]> danhSachHoanTra() throws SQLException {
        return query("""
                SELECT TOP (200) p.maPhieuNhap,p.maPhieuXuatGoc,p.ngayNhap,n.hoTen,p.ghiChu
                FROM dbo.PhieuNhapKho p JOIN dbo.NhanVien n ON n.maNhanVien=p.maNhanVien
                WHERE p.loaiNhap='HOAN_TRA' ORDER BY p.ngayNhap DESC,p.maPhieuNhap DESC
                """, 5);
    }

    public List<Object[]> chiTietHoanTra(String maPhieu) throws SQLException {
        return query("""
                SELECT d.maLo,l.soLo,COALESCE(l.maThuoc,l.maVatTu),COALESCE(t.tenThuoc,v.tenVatTu),d.soLuong
                FROM dbo.ChiTietPhieuNhap d JOIN dbo.PhieuNhapKho p ON p.maPhieuNhap=d.maPhieuNhap
                """ + MAT_HANG + " WHERE p.loaiNhap='HOAN_TRA' AND p.maPhieuNhap=? ORDER BY d.maLo", 5, maPhieu);
    }

    public void taoPhieuHoanTra(Connection con, String actor, String maPhieu, String maXuat,
                                String maLo, int soLuong, String lyDo) throws SQLException {
        String nhanVien = layMaNhanVien(con, actor);
        // Serialize returns for the same original issue before reading the cumulative quantity.
        try (PreparedStatement stmt = con.prepareStatement("""
                SELECT p.maPhieuXuat FROM dbo.PhieuXuatKho p WITH (UPDLOCK,HOLDLOCK)
                WHERE p.maPhieuXuat=? AND p.trangThai='HOAN_TAT'
                AND NOT EXISTS (SELECT 1 FROM dbo.TraNhaCungCap tr WHERE tr.maPhieuXuat=p.maPhieuXuat)
                """)) {
            stmt.setString(1, maXuat);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Không tìm thấy phiếu xuất gốc đã hoàn tất.");
            }
        }
        try (PreparedStatement stmt = con.prepareStatement("""
                SELECT d.soLuong,tra.daTra
                FROM dbo.ChiTietPhieuXuat d WITH (HOLDLOCK)
                CROSS APPLY (
                """ + TONG_DA_TRA + ") tra(daTra) WHERE d.maPhieuXuat=? AND d.maLo=?")) {
            stmt.setString(1, maXuat);
            stmt.setString(2, maLo);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Lô hàng không có trong phiếu xuất gốc.");
                long conLai = rs.getInt(1) - rs.getLong(2);
                if (soLuong <= 0 || soLuong > conLai) {
                    throw new IllegalArgumentException("Lô " + maLo + " chỉ còn được trả tối đa " + Math.max(0, conLai) + ".");
                }
            }
        }
        TonKhoSql.lockLot(con, maLo);
        TonKhoSql.requireUnlocked(con, maLo);
        try (PreparedStatement stmt = con.prepareStatement("""
                UPDATE l SET soLuongTon=l.soLuongTon+? FROM dbo.LoHang l
                WHERE l.maLo=? AND l.soLuongTon<=2147483647-? AND
                """ + TonKhoSql.usableExpiry("l"))) {
            stmt.setInt(1, soLuong);
            stmt.setString(2, maLo);
            stmt.setInt(3, soLuong);
            if (stmt.executeUpdate() != 1) {
                throw new IllegalArgumentException("Không thể nhập lại lô hết hạn, thuốc thiếu hạn dùng hoặc khi số tồn vượt giới hạn.");
            }
        }
        try (PreparedStatement stmt = con.prepareStatement("""
                INSERT INTO dbo.PhieuNhapKho
                    (maPhieuNhap,ngayNhap,trangThai,loaiNhap,maNhaCungCap,maPhieuXuatGoc,maNhanVien,ghiChu)
                VALUES (?,SYSDATETIME(),'HOAN_TAT','HOAN_TRA',NULL,?,?,?)
                """)) {
            stmt.setString(1, maPhieu);
            stmt.setString(2, maXuat);
            stmt.setString(3, nhanVien);
            stmt.setNString(4, lyDo);
            if (stmt.executeUpdate() != 1) throw new SQLException("Không ghi được phiếu hoàn trả.");
        }
        try (PreparedStatement stmt = con.prepareStatement("""
                INSERT INTO dbo.ChiTietPhieuNhap(maPhieuNhap,maLo,soLuong,donGiaNhap) VALUES (?,?,?,0)
                """)) {
            stmt.setString(1, maPhieu);
            stmt.setString(2, maLo);
            stmt.setInt(3, soLuong);
            if (stmt.executeUpdate() != 1) throw new SQLException("Không ghi được chi tiết hoàn trả.");
        }
        ghiNhatKy(con, actor, "Hoàn trả kho", "PhieuNhapKho", maPhieu);
    }

    public void taoPhieuNhap(Connection con, String accountId, String maPhieu, String maLo,
                             String soLo, String maNcc, String loaiHang, String maHang, LocalDate ngaySanXuat,
                             LocalDate hanSuDung, int soLuong, long donGia, String ghiChu) throws SQLException {
        String employeeId = layMaNhanVien(con, accountId);
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.PhieuNhapKho "
                + "(maPhieuNhap,ngayNhap,trangThai,loaiNhap,maNhaCungCap,maPhieuXuatGoc,maNhanVien,ghiChu) "
                + "VALUES (?,?,'HOAN_TAT','NHAP_NCC',?,NULL,?,?)")) {
            PhieuNhapKho phieu = new PhieuNhapKho(maPhieu, LocalDateTime.now(), "HOAN_TAT",
                    "NHAP_NCC", maNcc, null, employeeId, ghiChu);
            stmt.setString(1, phieu.getMaPhieuNhap());
            stmt.setTimestamp(2, Timestamp.valueOf(phieu.getNgayNhap()));
            stmt.setString(3, phieu.getMaNhaCungCap());
            stmt.setString(4, phieu.getMaNhanVien());
            stmt.setNString(5, phieu.getGhiChu());
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.LoHang "
                + "(maLo,soLo,ngaySanXuat,hanSuDung,maThuoc,maVatTu,maNhaCungCap,soLuongTon) VALUES (?,?,?,?,?,?,?,0)")) {
            stmt.setString(1, maLo);
            stmt.setString(2, soLo);
            setDate(stmt, 3, ngaySanXuat);
            setDate(stmt, 4, hanSuDung);
            stmt.setString(5, "THUOC".equals(loaiHang) ? maHang : null);
            stmt.setString(6, "VATTU".equals(loaiHang) ? maHang : null);
            stmt.setString(7, maNcc);
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietPhieuNhap "
                + "(maPhieuNhap,maLo,soLuong,donGiaNhap) VALUES (?,?,?,?)")) {
            ChiTietPhieuNhap chiTiet = new ChiTietPhieuNhap(maPhieu, maLo, soLuong, BigDecimal.valueOf(donGia));
            stmt.setString(1, chiTiet.getMaPhieuNhap());
            stmt.setString(2, chiTiet.getMaLo());
            stmt.setInt(3, chiTiet.getSoLuong());
            stmt.setLong(4, chiTiet.getDonGiaNhap().longValueExact());
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("UPDATE dbo.LoHang SET soLuongTon=? WHERE maLo=? AND soLuongTon=0")) {
            stmt.setInt(1, soLuong);
            stmt.setString(2, maLo);
            if (stmt.executeUpdate() != 1) throw new SQLException("Không cập nhật được tồn của lô mới.");
        }
        ghiNhatKy(con, accountId, "Tạo phiếu nhập kho", "PhieuNhapKho", maPhieu);
    }

    public void taoPhieuXuat(Connection con, String accountId, String maPhieu, String maLo,
                             String boPhanNhan, String nguoiNhan, String lyDo, int soLuong) throws SQLException {
        String employeeId = layMaNhanVien(con, accountId);
        TonKhoSql.lockLot(con, maLo);
        TonKhoSql.requireUnlocked(con, maLo);
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.PhieuXuatKho "
                + "(maPhieuXuat,ngayXuat,boPhanNhan,nguoiNhan,lyDo,trangThai,maNhanVien) VALUES (?,?,?,?,?,'HOAN_TAT',?)")) {
            PhieuXuatKho phieu = new PhieuXuatKho(maPhieu, LocalDateTime.now(), boPhanNhan,
                    nguoiNhan, lyDo, "HOAN_TAT", employeeId);
            stmt.setString(1, phieu.getMaPhieuXuat());
            stmt.setTimestamp(2, Timestamp.valueOf(phieu.getNgayXuat()));
            stmt.setNString(3, phieu.getBoPhanNhan());
            stmt.setNString(4, phieu.getNguoiNhan());
            stmt.setNString(5, phieu.getLyDo());
            stmt.setString(6, phieu.getMaNhanVien());
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("UPDATE l SET soLuongTon=l.soLuongTon-? FROM dbo.LoHang l WHERE l.maLo=? AND l.soLuongTon>=? AND " + TonKhoSql.usableExpiry("l"))) {
            stmt.setInt(1, soLuong);
            stmt.setString(2, maLo);
            stmt.setInt(3, soLuong);
            if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("Lô không tồn tại hoặc không đủ tồn kho.");
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietPhieuXuat (maPhieuXuat,maLo,soLuong) VALUES (?,?,?)")) {
            ChiTietPhieuXuat chiTiet = new ChiTietPhieuXuat(maPhieu, maLo, soLuong);
            stmt.setString(1, chiTiet.getMaPhieuXuat());
            stmt.setString(2, chiTiet.getMaLo());
            stmt.setInt(3, chiTiet.getSoLuong());
            stmt.executeUpdate();
        }
        ghiNhatKy(con, accountId, "Tạo phiếu xuất kho", "PhieuXuatKho", maPhieu);
    }

    public void taoYeuCauKiemKe(Connection con, String accountId, String maPhieu, String maLo,
                                int soLuongThucTe, String lyDo) throws SQLException {
        int soLuongHeThong = TonKhoSql.lockLot(con, maLo).stock();
        TonKhoSql.requireUnlocked(con, maLo);
        if (soLuongHeThong == soLuongThucTe) throw new IllegalArgumentException("Số thực tế bằng số hệ thống; không cần phiếu điều chỉnh.");
        taoDieuChinh(con, accountId, maPhieu, maLo, "KIEM_KE", soLuongHeThong, soLuongThucTe, lyDo);
    }

    public void taoYeuCauHuy(Connection con, String actor, String id, String lot, String type,
                             int quantity, String reason) throws SQLException {
        var current = TonKhoSql.lockLot(con, lot);
        TonKhoSql.requireUnlocked(con, lot);
        requireDisposal(type, quantity, current);
        taoDieuChinh(con, actor, id, lot, type, current.stock(), current.stock() - quantity, reason);
    }

    private static void requireDisposal(String type, int quantity, TonKhoSql.Lot lot) {
        if (!"HET_HAN".equals(type) && !"HU_HONG".equals(type)) throw new IllegalArgumentException("Loại phiếu hủy không hợp lệ.");
        if (quantity <= 0 || quantity > lot.stock()) throw new IllegalArgumentException("Số lượng hủy phải dương và không vượt tồn hiện tại.");
        if ("HET_HAN".equals(type) && (lot.expiry() == null || lot.expiry().isAfter(lot.today()))) {
            throw new IllegalArgumentException("Chỉ lập phiếu hết hạn cho lô có hạn dùng đã đến hoặc đã qua.");
        }
    }

    private static void taoDieuChinh(Connection con, String accountId, String maPhieu, String maLo,
                                    String type, int soLuongHeThong, int soLuongThucTe, String lyDo) throws SQLException {
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.PhieuDieuChinhKho "
                + "(maPhieu,loai,maTaiKhoanTao,thoiGianTao,lyDo,trangThai) VALUES (?,?,?,SYSUTCDATETIME(),?,'CHO_DUYET')")) {
            stmt.setString(1, maPhieu);
            stmt.setString(2, type);
            stmt.setString(3, accountId);
            stmt.setNString(4, lyDo);
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietDieuChinhKho "
                + "(maPhieu,maLo,soLuongHeThong,soLuongThucTe) VALUES (?,?,?,?)")) {
            stmt.setString(1, maPhieu);
            stmt.setString(2, maLo);
            stmt.setInt(3, soLuongHeThong);
            stmt.setInt(4, soLuongThucTe);
            stmt.executeUpdate();
        }
        ghiNhatKy(con, accountId, "Gửi yêu cầu điều chỉnh kho " + type, "PhieuDieuChinhKho", maPhieu);
    }

    /** Approve one pending stocktake; stale inventory fails the entire transaction. */
    public void duyetKiemKe(Connection con, String actor, String id) throws SQLException {
        String creator, status, type;
        try (PreparedStatement s = con.prepareStatement(
                "SELECT trangThai,maTaiKhoanTao,loai FROM dbo.PhieuDieuChinhKho WITH (UPDLOCK,HOLDLOCK) WHERE maPhieu=?")) {
            s.setString(1, id);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Không tìm thấy phiếu kiểm kê.");
                status = r.getString(1);
                creator = r.getString(2);
                type = r.getString(3);
            }
        }
        com.quanlynhakhoa.service.kho.quytrinh.QuyTacDuyetKho.requireApprover(status, creator, actor);
        // Materialize locked detail rows before updating lots: no nested active ResultSet.
        List<Object[]> lines = new ArrayList<>();
        try (PreparedStatement s = con.prepareStatement(
                "SELECT maLo,soLuongHeThong,soLuongThucTe FROM dbo.ChiTietDieuChinhKho WITH (UPDLOCK,HOLDLOCK) WHERE maPhieu=? ORDER BY maLo")) {
            s.setString(1, id);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) lines.add(new Object[]{r.getString(1), r.getInt(2), r.getInt(3)});
            }
        }
        if (lines.isEmpty()) throw new IllegalArgumentException("Phiếu kiểm kê không có dòng chi tiết.");
        for (Object[] row : lines) {
            String lot = (String) row[0];
            int oldStock = (Integer) row[1], actual = (Integer) row[2];
            com.quanlynhakhoa.service.kho.quytrinh.QuyTacDuyetKho.requireQuantity(oldStock, actual);
            var current = TonKhoSql.lockLot(con, lot);
            if (!"KIEM_KE".equals(type)) {
                TonKhoSql.requireUnlocked(con, lot);
                int disposal = oldStock - actual;
                requireDisposal(type, disposal, current);
                oldStock = current.stock();
                actual = oldStock - disposal;
            }
            try (PreparedStatement change = con.prepareStatement(
                    "UPDATE dbo.LoHang SET soLuongTon=? WHERE maLo=? AND soLuongTon=?")) {
                change.setInt(1, actual);
                change.setString(2, lot);
                change.setInt(3, oldStock);
                if (change.executeUpdate() != 1) {
                    throw new IllegalArgumentException("Tồn kho đã thay đổi từ lúc kiểm kê; phải kiểm kê lại.");
                }
            }
        }
        try (PreparedStatement s = con.prepareStatement(
                "UPDATE dbo.PhieuDieuChinhKho SET trangThai='DA_DUYET',maTaiKhoanDuyet=?,thoiGianDuyet=SYSUTCDATETIME() "
                + "WHERE maPhieu=? AND trangThai='CHO_DUYET' AND maTaiKhoanTao<>?")) {
            s.setString(1, actor);
            s.setString(2, id);
            s.setString(3, actor);
            if (s.executeUpdate() != 1) throw new IllegalArgumentException("Phiếu đã thay đổi trạng thái.");
        }
        ghiNhatKy(con, actor, "Duyệt điều chỉnh kho " + type, "PhieuDieuChinhKho", id);
    }

    public void tuChoiKiemKe(Connection con, String actor, String id, String reason) throws SQLException {
        try (PreparedStatement s = con.prepareStatement(
                "UPDATE dbo.PhieuDieuChinhKho SET trangThai='TU_CHOI',maTaiKhoanDuyet=?,thoiGianDuyet=SYSUTCDATETIME(),ghiChuDuyet=? "
                + "WHERE maPhieu=? AND trangThai='CHO_DUYET' AND maTaiKhoanTao<>?")) {
            s.setString(1, actor);
            s.setNString(2, reason);
            s.setString(3, id);
            s.setString(4, actor);
            if (s.executeUpdate() != 1) throw new IllegalArgumentException("Không thể từ chối phiếu hoặc người tạo đang tự xử lý.");
        }
        ghiNhatKy(con, actor, "Từ chối điều chỉnh kho", "PhieuDieuChinhKho", id);
    }
    public static String layMaNhanVien(Connection con, String accountId) throws SQLException {
        String sql = "SELECT nv.maNhanVien FROM dbo.TaiKhoan tk INNER JOIN dbo.NhanVien nv ON nv.maNhanVien=tk.maNhanVien "
                + "WHERE tk.maTaiKhoan=? AND tk.trangThai='HOAT_DONG' AND nv.trangThai='DANG_LAM_VIEC'";
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, accountId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Tài khoản chưa gắn với nhân viên đang làm việc; không thể lập chứng từ.");
                return rs.getString(1);
            }
        }
    }

    public static void ghiNhatKy(Connection con, String accountId, String action, String object, String id) throws SQLException {
        String sql = "INSERT INTO dbo.NhatKyThaoTac (loaiTacNhan,maTaiKhoan,chucNang,hanhDong,ketQua,doiTuong,maDoiTuong) "
                + "VALUES ('ACCOUNT',?,N'Kho',?,'SUCCESS',?,?)";
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, accountId);
            stmt.setNString(2, action);
            stmt.setString(3, object);
            stmt.setString(4, id);
            if (stmt.executeUpdate() != 1) throw new SQLException("Không ghi được nhật ký kho.");
        }
    }

    private List<Object[]> query(String sql, int width, String... params) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) stmt.setString(i + 1, params[i]);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Object[] row = new Object[width];
                    for (int i = 0; i < width; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    private static void setDate(PreparedStatement stmt, int index, LocalDate value) throws SQLException {
        if (value == null) stmt.setDate(index, null);
        else stmt.setDate(index, Date.valueOf(value));
    }
}
