package com.quanlynhakhoa.dao.kho.lohang;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.kho.quytrinh.TonKhoSql;
import com.quanlynhakhoa.model.kho.ThongTinLoHang;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** DAO chỉ đọc dbo.LoHang; tồn kho không được cập nhật trực tiếp ở màn hình tra cứu. */
public class LoHangDao {
    private static final String BASE_QUERY = """
            WITH cfg AS (SELECT CAST(? AS int) AS days)
            SELECT TOP (1000)
                   l.maLo, l.soLo, l.ngaySanXuat, l.hanSuDung,
                   l.maThuoc, l.maVatTu,
                   COALESCE(t.tenThuoc, v.tenVatTu) AS tenHang,
                   l.maNhaCungCap, ncc.tenNhaCungCap, l.soLuongTon,
                   CASE WHEN l.hanSuDung<=%1$s THEN N'Hết hạn'
                        WHEN l.hanSuDung IS NULL AND l.maThuoc IS NOT NULL THEN N'Thuốc thiếu hạn dùng'
                        WHEN l.soLuongTon=0 THEN N'Hết tồn'
                        WHEN NOT (%2$s) THEN N'Đang kiểm kê'
                        WHEN l.hanSuDung<=DATEADD(day,cfg.days,%1$s) THEN N'Sắp hết hạn'
                        WHEN l.hanSuDung IS NULL THEN N'Không áp dụng hạn dùng'
                        ELSE N'Còn hạn' END AS tinhTrangTon
            FROM dbo.LoHang AS l
            LEFT JOIN dbo.Thuoc AS t ON t.maThuoc = l.maThuoc
            LEFT JOIN dbo.VatTu AS v ON v.maVatTu = l.maVatTu
            INNER JOIN dbo.NhaCungCap AS ncc ON ncc.maNhaCungCap = l.maNhaCungCap
            CROSS JOIN cfg
            WHERE (? = '' OR l.maLo LIKE ? OR l.soLo LIKE ? OR l.maThuoc LIKE ?
                   OR l.maVatTu LIKE ? OR t.tenThuoc LIKE ? OR v.tenVatTu LIKE ?
                   OR l.maNhaCungCap LIKE ? OR ncc.tenNhaCungCap LIKE ?)
              AND (? = 'ALL' OR (? = 'THUOC' AND l.maThuoc IS NOT NULL)
                   OR (? = 'VATTU' AND l.maVatTu IS NOT NULL))
              AND (? = 'ALL'
                   OR (? = 'HET_HAN' AND l.hanSuDung<=%1$s)
                   OR (? = 'CON_HAN' AND %3$s)
                   OR (? = 'SAP_HET_HAN' AND l.hanSuDung>%1$s AND l.hanSuDung<=DATEADD(day,cfg.days,%1$s)))
            """.formatted(TonKhoSql.TODAY, TonKhoSql.unlocked("l"), TonKhoSql.available("l"));

    public List<ThongTinLoHang> timKiem(String tuKhoa, String loaiHang, String hanSuDung)
            throws SQLException {
        String sql = BASE_QUERY + " ORDER BY CASE WHEN l.hanSuDung IS NULL THEN 1 ELSE 0 END, "
                + "l.hanSuDung, l.maLo";
        String keyword = tuKhoa == null ? "" : tuKhoa.trim();
        String like = "%" + keyword + "%";
        String kind = loaiHang == null ? ThongTinLoHang.LOAI_TAT_CA : loaiHang;
        String expiry = hanSuDung == null ? ThongTinLoHang.HAN_TAT_CA : hanSuDung;
        List<ThongTinLoHang> result = new ArrayList<>();
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setInt(1, TonKhoSql.expirationDays(con));
            stmt.setString(2, keyword);
            for (int i = 2; i <= 9; i++) {
                if (i == 6 || i == 7 || i == 9) stmt.setNString(i+1, like);
                else stmt.setString(i+1, like);
            }
            stmt.setString(12, kind);
            stmt.setString(11, kind);
            stmt.setString(13, kind);
            stmt.setString(14, expiry);
            stmt.setString(15, expiry);
            stmt.setString(16, expiry);
            stmt.setString(17, expiry);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) result.add(docMotDong(rs));
            }
        }
        return result;
    }

    private ThongTinLoHang docMotDong(ResultSet rs) throws SQLException {
        Date ngaySanXuat = rs.getDate("ngaySanXuat");
        Date hanSuDung = rs.getDate("hanSuDung");
        ThongTinLoHang result = new ThongTinLoHang(
                rs.getString("maLo"),
                rs.getString("soLo"),
                ngaySanXuat == null ? null : ngaySanXuat.toLocalDate(),
                hanSuDung == null ? null : hanSuDung.toLocalDate(),
                rs.getString("maThuoc"),
                rs.getString("maVatTu"),
                rs.getNString("tenHang"),
                rs.getString("maNhaCungCap"),
                rs.getNString("tenNhaCungCap"),
                rs.getInt("soLuongTon"));
        result.setTrangThaiTon(rs.getNString("tinhTrangTon"));
        return result;
    }
}
