package com.quanlynhakhoa.dao.nhansu;

import com.quanlynhakhoa.entity.DanhGiaNhanSu;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class DanhGiaNhanSuDao {
    public record Score(int order, String criterion, int points) {}
    public record Row(DanhGiaNhanSu evaluation, String employee, String evaluator,
                      boolean canEdit, List<Score> scores) {}

    public List<Row> list(Connection c, String account, boolean management) throws SQLException {
        String sql = """
                SELECT d.*, n.hoTen AS tenNhanVien, q.hoTen AS tenNguoiDanhGia, a.maNhanVien AS actor,
                       t.thuTu,t.tieuChi,t.diem AS diemTieuChi
                FROM dbo.DanhGiaNhanSu d
                JOIN dbo.NhanVien n ON n.maNhanVien=d.maNhanVien
                JOIN dbo.NhanVien q ON q.maNhanVien=d.maNguoiDanhGia
                JOIN dbo.TaiKhoan a ON a.maTaiKhoan=?
                LEFT JOIN dbo.ChiTietDanhGia t ON t.maDanhGia=d.maDanhGia
                """ + (management ? "" : " WHERE d.maNhanVien=a.maNhanVien AND d.trangThai='DA_GUI' ")
                + " ORDER BY d.kyDanhGia DESC,d.ngayDanhGia DESC,n.hoTen,d.maDanhGia,t.thuTu";
        try (var p = query(c, sql)) {
            p.setString(1, account);
            try (var r = p.executeQuery()) {
                var byId = new LinkedHashMap<String, Row>();
                while (r.next()) {
                    String id = r.getString("maDanhGia");
                    Row row = byId.get(id);
                    if (row == null) {
                        var review = new DanhGiaNhanSu(id, r.getString("maNhanVien"), r.getString("maNguoiDanhGia"),
                                r.getString("kyDanhGia"), r.getDate("ngayDanhGia").toLocalDate(), r.getBigDecimal("diem"),
                                r.getNString("nhanXet"), r.getString("trangThai"));
                        boolean editable = management
                                && review.getKyDanhGia().matches("[0-9]{4}-(0[1-9]|1[0-2])")
                                && review.getMaNguoiDanhGia().equals(r.getString("actor"));
                        row = new Row(review, r.getNString("tenNhanVien"), r.getNString("tenNguoiDanhGia"),
                                editable, new ArrayList<>());
                        byId.put(id, row);
                    }
                    int order = r.getInt("thuTu");
                    if (!r.wasNull()) row.scores().add(new Score(order, r.getNString("tieuChi"), r.getInt("diemTieuChi")));
                }
                return byId.values().stream().map(row -> new Row(row.evaluation(), row.employee(),
                        row.evaluator(), row.canEdit(), List.copyOf(row.scores()))).toList();
            }
        }
    }

    public void insert(Connection c, String id, String account, String employee, String period, LocalDate today,
                       BigDecimal average, String comment, String state) throws SQLException {
        try (var p = query(c, """
                INSERT INTO dbo.DanhGiaNhanSu(maDanhGia,maNhanVien,maNguoiDanhGia,kyDanhGia,ngayDanhGia,diem,nhanXet,trangThai)
                SELECT ?, n.maNhanVien, a.maNhanVien, ?, ?, ?, NULLIF(?,N''), ?
                FROM dbo.TaiKhoan a
                JOIN dbo.NhanVien n ON n.maNhanVien=? AND n.trangThai='DANG_LAM_VIEC'
                WHERE a.maTaiKhoan=? AND a.maNhanVien<>n.maNhanVien
                """)) {
            p.setString(1, id);
            p.setString(2, period);
            p.setDate(3, Date.valueOf(today));
            p.setBigDecimal(4, average);
            p.setNString(5, comment);
            p.setString(6, state);
            p.setString(7, employee);
            p.setString(8, account);
            requireOne(p, "Cần hồ sơ nhân viên của người đánh giá và nhân viên đang làm việc khác chính mình.");
        }
    }

    public void update(Connection c, String id, String account, String period, LocalDate today,
                       BigDecimal average, String comment, String state, String expectedState) throws SQLException {
        try (var p = query(c, """
                UPDATE d SET ngayDanhGia=?, diem=?, nhanXet=NULLIF(?,N''), trangThai=?
                FROM dbo.DanhGiaNhanSu d
                JOIN dbo.TaiKhoan a ON a.maNhanVien=d.maNguoiDanhGia
                WHERE d.maDanhGia=? AND a.maTaiKhoan=? AND d.kyDanhGia=?
                  AND d.trangThai=?
                """)) {
            p.setDate(1, Date.valueOf(today));
            p.setBigDecimal(2, average);
            p.setNString(3, comment);
            p.setString(4, state);
            p.setString(5, id);
            p.setString(6, account);
            p.setString(7, period);
            p.setString(8, expectedState);
            requireOne(p, "Chỉ người lập được sửa đánh giá. Trạng thái có thể đã thay đổi, hãy tải lại danh sách.");
        }
    }

    public void replaceScores(Connection c, String id, List<Score> scores, boolean existing) throws SQLException {
        if (existing) {
            try (var p = query(c, "DELETE FROM dbo.ChiTietDanhGia WHERE maDanhGia=?")) {
                p.setString(1, id);
                p.executeUpdate();
            }
        }
        try (var p = query(c, "INSERT INTO dbo.ChiTietDanhGia(maDanhGia,thuTu,tieuChi,diem) VALUES(?,?,?,?)")) {
            for (Score score : scores) {
                p.setString(1, id);
                p.setInt(2, score.order());
                p.setNString(3, score.criterion());
                p.setInt(4, score.points());
                if (p.executeUpdate() != 1) throw new SQLException("Không ghi được điểm tiêu chí.");
            }
        }
    }

    private static PreparedStatement query(Connection c, String sql) throws SQLException {
        var p = c.prepareStatement(sql);
        p.setQueryTimeout(12);
        return p;
    }

    private static void requireOne(PreparedStatement p, String error) throws SQLException {
        if (p.executeUpdate() != 1) throw new IllegalArgumentException(error);
    }
}
