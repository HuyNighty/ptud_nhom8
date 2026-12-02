package com.quanlynhakhoa.dao.kho.hopcapcuu;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.kho.quytrinh.QuyTrinhKhoDao;
import com.quanlynhakhoa.model.kho.DongKiemTraCapCuu;
import com.quanlynhakhoa.service.kho.hopcapcuu.QuyTacHopCapCuu;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** JDBC persistence for first-aid-kit catalogue and inspection history. */
public final class HopCapCuuDao {
    private static final int MINIMUM_EXPIRY_DAYS = 30;

    public List<Object[]> danhMuc() throws SQLException {
        String sql = "SELECT maMuc,tenMuc,donViTinh,soLuongToiThieu,soLuongHienCo,hanSuDungGanNhat,maThuoc,maVatTu,ghiChu "
                + "FROM dbo.DanhMucCapCuu WHERE dangApDung=1 ORDER BY tenMuc";
        return query(sql, 9);
    }

    public List<Object[]> lichSu() throws SQLException {
        String sql = "SELECT TOP (200) k.maKiemTra,k.thoiGian,nv.hoTen,k.ketQua,k.ghiChu,COUNT(d.maMuc) "
                + "FROM dbo.KiemTraCapCuu k INNER JOIN dbo.NhanVien nv ON nv.maNhanVien=k.maNhanVien "
                + "LEFT JOIN dbo.ChiTietKiemTraCapCuu d ON d.maKiemTra=k.maKiemTra "
                + "GROUP BY k.maKiemTra,k.thoiGian,nv.hoTen,k.ketQua,k.ghiChu ORDER BY k.thoiGian DESC";
        return query(sql, 6);
    }

    public LocalDate ngayKiemTraGanNhat() throws SQLException {
        String sql = "SELECT MAX(CAST(thoiGian AS date)) FROM dbo.KiemTraCapCuu";
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (!rs.next()) return null;
            Date value = rs.getDate(1);
            return value == null ? null : value.toLocalDate();
        }
    }

    public List<Object[]> chiTiet(String id) throws SQLException {
        List<Object[]> rows = new ArrayList<>();
        String sql = "SELECT d.maMuc,m.tenMuc,d.soLuongThucTe,m.soLuongToiThieu,d.hanSuDung,d.dat "
                + "FROM dbo.ChiTietKiemTraCapCuu d INNER JOIN dbo.DanhMucCapCuu m ON m.maMuc=d.maMuc "
                + "WHERE d.maKiemTra=? ORDER BY d.maMuc";
        try (Connection con = TeamDevConnection.open(); PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, id);
            try (ResultSet r = stmt.executeQuery()) {
                while (r.next()) {
                    Date expiry = r.getDate(5);
                    rows.add(new Object[]{r.getString(1), r.getNString(2), r.getInt(3), r.getInt(4),
                            expiry == null ? null : expiry.toLocalDate(), r.getBoolean(6)});
                }
            }
        }
        return rows;
    }

    public void ghiKiemTra(Connection con, String accountId, String checkId, String note,
                           List<DongKiemTraCapCuu> lines) throws SQLException {
        String employee = QuyTrinhKhoDao.layMaNhanVien(con, accountId);
        boolean allOk = true;
        List<Object[]> values = new ArrayList<>();

        // A partial inspection is not a complete signed inspection report.
        try (PreparedStatement count = con.prepareStatement(
                "SELECT COUNT(*) FROM dbo.DanhMucCapCuu WITH (HOLDLOCK) WHERE dangApDung=1");
             ResultSet result = count.executeQuery()) {
            result.next();
            if (result.getInt(1) != lines.size()) {
                throw new IllegalArgumentException("Cần kiểm tra đủ mọi mục đang áp dụng.");
            }
        }

        String select = "SELECT soLuongToiThieu,hanSuDungGanNhat FROM dbo.DanhMucCapCuu WITH (UPDLOCK,HOLDLOCK) "
                + "WHERE maMuc=? AND dangApDung=1";
        LocalDate today = LocalDate.now();
        for (DongKiemTraCapCuu line : lines) {
            int minimum;
            Date configuredExpiry;
            try (PreparedStatement stmt = con.prepareStatement(select)) {
                stmt.setString(1, line.itemId());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Mã mục hộp cấp cứu không còn áp dụng: " + line.itemId());
                    }
                    minimum = rs.getInt(1);
                    configuredExpiry = rs.getDate(2);
                }
            }
            LocalDate nearestExpiry = configuredExpiry == null ? null : configuredExpiry.toLocalDate();
            boolean passed = QuyTacHopCapCuu.itemPasses(minimum, line.actualQuantity(), nearestExpiry,
                    line.expiry(), today, MINIMUM_EXPIRY_DAYS);
            allOk &= passed;
            values.add(new Object[]{line, passed});
        }

        try (PreparedStatement stmt = con.prepareStatement(
                "INSERT INTO dbo.KiemTraCapCuu(maKiemTra,thoiGian,maNhanVien,ketQua,ghiChu) "
                        + "VALUES (?,SYSUTCDATETIME(),?,?,?)")) {
            stmt.setString(1, checkId);
            stmt.setString(2, employee);
            stmt.setString(3, allOk ? "DAT" : "CAN_BO_SUNG");
            stmt.setNString(4, note);
            stmt.executeUpdate();
        }

        try (PreparedStatement stmt = con.prepareStatement(
                "INSERT INTO dbo.ChiTietKiemTraCapCuu(maKiemTra,maMuc,soLuongThucTe,hanSuDung,dat) VALUES (?,?,?,?,?)")) {
            for (Object[] value : values) {
                DongKiemTraCapCuu line = (DongKiemTraCapCuu) value[0];
                stmt.setString(1, checkId);
                stmt.setString(2, line.itemId());
                stmt.setInt(3, line.actualQuantity());
                if (line.expiry() == null) stmt.setDate(4, null);
                else stmt.setDate(4, Date.valueOf(line.expiry()));
                stmt.setBoolean(5, (Boolean) value[1]);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }

        // The catalogue is the current on-hand snapshot used to prefill the next inspection.
        try (PreparedStatement stmt = con.prepareStatement(
                "UPDATE dbo.DanhMucCapCuu SET soLuongHienCo=?,hanSuDungGanNhat=? "
                        + "WHERE maMuc=? AND dangApDung=1")) {
            for (Object[] value : values) {
                DongKiemTraCapCuu line = (DongKiemTraCapCuu) value[0];
                stmt.setInt(1, line.actualQuantity());
                if (line.expiry() == null) stmt.setDate(2, null);
                else stmt.setDate(2, Date.valueOf(line.expiry()));
                stmt.setString(3, line.itemId());
                stmt.addBatch();
            }
            int[] updated = stmt.executeBatch();
            for (int count : updated) {
                if (count != 1 && count != PreparedStatement.SUCCESS_NO_INFO) {
                    throw new SQLException("Danh mục hộp cấp cứu đã thay đổi trong lúc lưu kiểm tra.");
                }
            }
        }
        QuyTrinhKhoDao.ghiNhatKy(con, accountId, "Ghi nhận kiểm tra hộp cấp cứu", "KiemTraCapCuu", checkId);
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
