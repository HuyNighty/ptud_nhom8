package com.quanlynhakhoa.dao.kho.hopcapcuu;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.model.kho.DongKiemTraCapCuu;
import com.quanlynhakhoa.dao.kho.quytrinh.QuyTrinhKhoDao;
import com.quanlynhakhoa.service.kho.hopcapcuu.QuyTacHopCapCuu;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class HopCapCuuDao {
    public List<Object[]> danhMuc() throws SQLException {
        String sql = "SELECT maMuc,tenMuc,donViTinh,soLuongToiThieu,soLuongHienCo,hanSuDungGanNhat,ghiChu,laDuLieuMau FROM dbo.DanhMucCapCuu WHERE dangApDung=1 ORDER BY tenMuc,maMuc";
        return query(sql, 8);
    }

    public List<Object[]> lichSu() throws SQLException {
        String sql = "SELECT TOP (200) k.maKiemTra,k.thoiGian,nv.hoTen,k.ketQua,k.ghiChu,COUNT(d.maMuc) FROM dbo.KiemTraCapCuu k INNER JOIN dbo.NhanVien nv ON nv.maNhanVien=k.maNhanVien LEFT JOIN dbo.ChiTietKiemTraCapCuu d ON d.maKiemTra=k.maKiemTra GROUP BY k.maKiemTra,k.thoiGian,nv.hoTen,k.ketQua,k.ghiChu ORDER BY k.thoiGian DESC,k.maKiemTra DESC";
        return query(sql, 6);
    }

    public List<Object[]> chiTiet(String id) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String sql = "SELECT d.maMuc,m.tenMuc,d.soLuongThucTe,d.hanSuDung,d.dat "
                + "FROM dbo.ChiTietKiemTraCapCuu d INNER JOIN dbo.DanhMucCapCuu m ON m.maMuc=d.maMuc "
                + "WHERE d.maKiemTra=? ORDER BY d.maMuc";
        try (Connection con = TeamDevConnection.open(); PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, id);
            try (ResultSet r = stmt.executeQuery()) {
                while (r.next()) rows.add(new Object[]{r.getString(1), r.getNString(2), r.getInt(3), r.getDate(4), r.getBoolean(5)});
            }
        }
        return rows;
    }
    public void ghiKiemTra(Connection con, String accountId, String checkId, String note, List<DongKiemTraCapCuu> lines) throws SQLException {
        String employee = QuyTrinhKhoDao.layMaNhanVien(con, accountId);
        int minimumExpiryDays = minimumExpiryDays(con);
        LocalDate today = LocalDate.now();
        boolean allOk = true;
        List<Object[]> values = new ArrayList<>();
        // A partial inspection is not a complete signed inspection report.
        try (PreparedStatement count = con.prepareStatement("SELECT COUNT(*) FROM dbo.DanhMucCapCuu WITH (HOLDLOCK) WHERE dangApDung=1");
             ResultSet result = count.executeQuery()) {
            result.next();
            if (result.getInt(1) != lines.size()) throw new IllegalArgumentException("Cần kiểm tra đủ mọi mục đang áp dụng.");
        }
        String select = "SELECT soLuongToiThieu,hanSuDungGanNhat FROM dbo.DanhMucCapCuu WITH (HOLDLOCK) WHERE maMuc=? AND dangApDung=1";

        for (DongKiemTraCapCuu line : lines) {
            int min;
            Date nearestExpiry;
            try (PreparedStatement stmt = con.prepareStatement(select)) {
                stmt.setString(1, line.itemId());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("Mã mục hộp cấp cứu không còn áp dụng: " + line.itemId());
                    min = rs.getInt(1);
                    nearestExpiry = rs.getDate(2);
                }
            }
            boolean passed = QuyTacHopCapCuu.itemPasses(min, line.actualQuantity(),
                    nearestExpiry == null ? null : nearestExpiry.toLocalDate(), line.expiry(), today, minimumExpiryDays);
            allOk &= passed;
            values.add(new Object[]{line, passed});
        }

        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.KiemTraCapCuu(maKiemTra,thoiGian,maNhanVien,ketQua,ghiChu) VALUES (?,SYSUTCDATETIME(),?,?,?)")) {
            stmt.setString(1, checkId);
            stmt.setString(2, employee);
            stmt.setString(3, allOk ? "DAT" : "CAN_BO_SUNG");
            stmt.setNString(4, note);
            stmt.executeUpdate();
        }

        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietKiemTraCapCuu(maKiemTra,maMuc,soLuongThucTe,hanSuDung,dat) VALUES (?,?,?,?,?)")) {
            for (Object[] value : values) {
                DongKiemTraCapCuu line = (DongKiemTraCapCuu) value[0];
                stmt.setString(1, checkId);
                stmt.setString(2, line.itemId());
                stmt.setInt(3, line.actualQuantity());
                if (line.expiry() == null) {
                    stmt.setDate(4, null);
                } else {
                    stmt.setDate(4, Date.valueOf(line.expiry()));
                }
                stmt.setBoolean(5, (Boolean) value[1]);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
        QuyTrinhKhoDao.ghiNhatKy(con, accountId, "Ghi nhận kiểm tra hộp cấp cứu", "KiemTraCapCuu", checkId);
    }

    private static int minimumExpiryDays(Connection con) throws SQLException {
        String sql = "SELECT giaTri FROM dbo.ThamSoHeThong WHERE ten='SO_NGAY_HSD_CAP_CUU'";
        try (PreparedStatement stmt = con.prepareStatement(sql); ResultSet result = stmt.executeQuery()) {
            if (!result.next()) return 30; // UC34 default when the site has no override.
            try {
                int days = Integer.parseInt(result.getString(1).trim());
                if (days > 0) return days;
            } catch (NumberFormatException invalid) {
                // Invalid configured values must be corrected before an inspection is recorded.
            }
            throw new IllegalArgumentException("Ngưỡng hạn dùng hộp cấp cứu phải là số ngày nguyên dương.");
        }
    }

    private List<Object[]> query(String sql, int width) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                Object[] row = new Object[width];
                for (int i = 0; i < width; i++) row[i] = rs.getObject(i + 1);
                rows.add(row);
            }
        }
        return rows;
    }
}
