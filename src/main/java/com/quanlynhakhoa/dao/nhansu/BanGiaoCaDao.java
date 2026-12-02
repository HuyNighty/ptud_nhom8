package com.quanlynhakhoa.dao.nhansu;

import com.quanlynhakhoa.entity.BanGiaoCa;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Timestamp;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public final class BanGiaoCaDao {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public record Row(BanGiaoCa handover, String giver, String recipient, String fromShift,
                      String toShift, boolean canConfirm, boolean canCancel) {}
    public record Assignment(String id, String employee, String shift, String starts) {
        @Override public String toString() { return employee + " — " + shift + " (" + starts + ")"; }
    }
    public record Choice(Assignment giver, Assignment recipient, BigDecimal expectedCash) {
        public Choice(Assignment giver, Assignment recipient) { this(giver, recipient, null); }
    }

    private static final String ELIGIBLE = """
            WITH Eligible AS (
            SELECT g.maPhanCong AS giverId, ng.hoTen AS giverName, cg.tenCa AS giverShift,
                   cg.gioBatDau AS giverStart, n.maPhanCong AS recipientId, nn.hoTen AS recipientName,
                   cn.tenCa AS recipientShift, cn.gioBatDau AS recipientStart,
                   g.ngayLam, g.maNhanVien AS giverEmployee, n.maNhanVien AS recipientEmployee,
                   g.maCa AS giverShiftId, n.maCa AS recipientShiftId, a.maTaiKhoan,
                   DENSE_RANK() OVER (PARTITION BY g.maPhanCong ORDER BY cn.gioBatDau) AS shiftRank
            FROM dbo.PhanCong g
            JOIN dbo.TaiKhoan a ON a.maNhanVien=g.maNhanVien
            JOIN dbo.NhanVien ng ON ng.maNhanVien=g.maNhanVien AND ng.trangThai='DANG_LAM_VIEC'
            JOIN dbo.CaLamViec cg ON cg.maCa=g.maCa
            JOIN dbo.PhanCong n ON n.ngayLam=g.ngayLam AND n.maNhanVien<>g.maNhanVien
            JOIN dbo.CaLamViec cn ON cn.maCa=n.maCa AND cn.gioBatDau>=cg.gioKetThuc
            JOIN dbo.NhanVien nn ON nn.maNhanVien=n.maNhanVien AND nn.trangThai='DANG_LAM_VIEC'
            JOIN dbo.TaiKhoan an ON an.maNhanVien=n.maNhanVien AND an.trangThai='HOAT_DONG'
            WHERE a.maTaiKhoan=? AND g.ngayLam=?
              AND g.trangThai<>'DA_HUY' AND n.trangThai<>'DA_HUY'
            )
            """;

    private static final String RECIPIENT_HAS_SHIFT = """
            EXISTS (SELECT 1 FROM dbo.PhanCong p WHERE p.maNhanVien=b.maNguoiNhan
                    AND p.maCa=b.maCaNhan AND p.ngayLam=b.ngay AND p.trangThai<>'DA_HUY')
            """;

    public List<Choice> choices(Connection c, String account, LocalDate day) throws SQLException {
        String sql = ELIGIBLE + """
                SELECT giverId,giverName,giverShift,CONVERT(char(5),giverStart,108),
                       recipientId,recipientName,recipientShift,CONVERT(char(5),recipientStart,108)
                FROM Eligible WHERE shiftRank=1
                ORDER BY giverStart, recipientStart, recipientName, recipientId
                """;
        try (var p = query(c, sql)) {
            p.setString(1, account);
            p.setDate(2, Date.valueOf(day));
            try (var r = p.executeQuery()) {
                List<Choice> rows = new ArrayList<>();
                while (r.next()) rows.add(new Choice(assignment(r, 1), assignment(r, 5)));
                return List.copyOf(rows);
            }
        }
    }

    private Assignment assignment(ResultSet r, int start) throws SQLException {
        return new Assignment(r.getString(start), r.getNString(start + 1), r.getNString(start + 2), r.getString(start + 3));
    }

    public List<Row> list(Connection c, String account, boolean all) throws SQLException {
        String sql = """
                SELECT b.*, g.hoTen AS tenNguoiGiao, n.hoTen AS tenNguoiNhan,
                       cg.tenCa AS tenCaGiao, cn.tenCa AS tenCaNhan, a.maNhanVien AS currentEmployee,
                       CASE WHEN
                """ + RECIPIENT_HAS_SHIFT + """
                       THEN 1 ELSE 0 END AS recipientAssigned
                FROM dbo.BanGiaoCa b
                JOIN dbo.NhanVien g ON g.maNhanVien=b.maNguoiGiao
                JOIN dbo.NhanVien n ON n.maNhanVien=b.maNguoiNhan
                JOIN dbo.CaLamViec cg ON cg.maCa=b.maCaGiao
                JOIN dbo.CaLamViec cn ON cn.maCa=b.maCaNhan
                JOIN dbo.TaiKhoan a ON a.maTaiKhoan=?
                WHERE (?=1 OR a.maNhanVien IN (b.maNguoiGiao,b.maNguoiNhan))
                ORDER BY b.ngay DESC, b.thoiGian DESC, b.maBanGiao DESC
                """;
        try (var p = query(c, sql)) {
            p.setString(1, account);
            p.setBoolean(2, all);
            try (var r = p.executeQuery()) {
                List<Row> rows = new ArrayList<>();
                while (r.next()) {
                    var b = new BanGiaoCa(r.getString("maBanGiao"), time(r, "thoiGian"), r.getNString("noiDung"),
                            r.getString("trangThai"), r.getDate("ngay").toLocalDate(), r.getString("maNguoiGiao"),
                            r.getString("maNguoiNhan"), r.getString("maCaGiao"), r.getString("maCaNhan"),
                            r.getBoolean("coChenhLech"), r.getString("maTaiKhoanTao"), r.getString("maTaiKhoanXacNhan"),
                            time(r, "thoiGianXacNhan"), r.getNString("ghiChuXacNhan"), r.getString("maTaiKhoanHuy"),
                            time(r, "thoiGianHuy"), r.getNString("lyDoHuy"),
                            r.getBigDecimal("tienMatDuKien"), r.getBigDecimal("tienMatThucDem"));
                    boolean pending = "CHO_BAN_GIAO".equals(b.getTrangThai());
                    String employee = r.getString("currentEmployee");
                    rows.add(new Row(b, r.getNString("tenNguoiGiao"), r.getNString("tenNguoiNhan"),
                            r.getNString("tenCaGiao"), r.getNString("tenCaNhan"),
                            pending && b.getMaNguoiNhan().equals(employee) && !account.equals(b.getMaTaiKhoanTao())
                                    && r.getBoolean("recipientAssigned"),
                            pending && b.getMaNguoiGiao().equals(employee)));
                }
                return List.copyOf(rows);
            }
        }
    }

    public void insert(Connection c, String id, String account, LocalDate day, String giver,
                       String recipient, String content, boolean discrepancy, BigDecimal expected) throws SQLException {
        String sql = ELIGIBLE + """
                INSERT INTO dbo.BanGiaoCa(maBanGiao,thoiGian,noiDung,ngay,maNguoiGiao,maNguoiNhan,
                                         maCaGiao,maCaNhan,coChenhLech,maTaiKhoanTao,tienMatDuKien)
                SELECT ?, SYSDATETIME(), ?, ngayLam, giverEmployee, recipientEmployee,
                       giverShiftId, recipientShiftId, ?, maTaiKhoan, ?
                FROM Eligible WHERE shiftRank=1 AND giverId=? AND recipientId=?
                """;
        try (var p = query(c, sql)) {
            p.setString(1, account);
            p.setDate(2, Date.valueOf(day));
            p.setString(3, id);
            p.setNString(4, content);
            p.setBoolean(5, discrepancy);
            p.setBigDecimal(6, expected);
            p.setString(7, giver);
            p.setString(8, recipient);
            requireOne(p, "Ca giao hoặc ca nhận không còn hợp lệ. Hãy tải lại lựa chọn.");
        }
    }

    public BigDecimal expectedCash(Connection c, String account, LocalDate day, String giver,
                                   boolean requireEnded) throws SQLException {
        String sql = """
                SELECT p.maNhanVien, ca.gioBatDau, ca.gioKetThuc, SYSDATETIME() AS serverNow,
                       DATEPART(TZOFFSET,SYSDATETIMEOFFSET()) AS serverOffsetMinutes
                FROM dbo.PhanCong p JOIN dbo.CaLamViec ca ON ca.maCa=p.maCa
                JOIN dbo.TaiKhoan a ON a.maNhanVien=p.maNhanVien
                JOIN dbo.NhanVien n ON n.maNhanVien=p.maNhanVien AND n.chucDanh='LT'
                WHERE a.maTaiKhoan=? AND p.maPhanCong=? AND p.ngayLam=? AND p.trangThai<>'DA_HUY'
                """;
        String employee;
        LocalDateTime start;
        LocalDateTime end;
        try (var p = query(c, sql)) {
            p.setString(1, account);
            p.setString(2, giver);
            p.setDate(3, Date.valueOf(day));
            try (var r = p.executeQuery()) {
                if (!r.next()) return null;
                employee = r.getString(1);
                // Billing stores CURRENT_TIMESTAMP as SQL Server wall time. Schedule times are clinic wall time.
                ZoneOffset serverOffset = ZoneOffset.ofTotalSeconds(60 * r.getInt(5));
                start = day.atTime(r.getTime(2).toLocalTime()).atZone(CLINIC_ZONE)
                        .withZoneSameInstant(serverOffset).toLocalDateTime();
                end = day.atTime(r.getTime(3).toLocalTime()).atZone(CLINIC_ZONE)
                        .withZoneSameInstant(serverOffset).toLocalDateTime();
                if (requireEnded && r.getTimestamp(4).toLocalDateTime().isBefore(end)) {
                    throw new IllegalArgumentException("Chỉ chốt tiền mặt khi ca giao đã kết thúc.");
                }
            }
        }
        return cashInWindow(c, employee, start, end);
    }

    private BigDecimal cashInWindow(Connection c, String employee, LocalDateTime start, LocalDateTime end) throws SQLException {
        // Same event timing as DongTienHoaDon, scoped to the original collector and cash method.
        String sql = """
                SELECT COALESCE(SUM(f.amount),0) FROM (
                    SELECT t.soTien AS amount FROM dbo.ThanhToan t WITH (HOLDLOCK)
                    WHERE t.maNhanVien=? AND t.phuongThuc='TIEN_MAT' AND t.thoiGian>=? AND t.thoiGian<?
                      AND (t.trangThai='THANH_CONG' OR
                           (t.trangThai IN ('DA_HUY','DA_HOAN_TIEN') AND t.thoiGianHuy IS NOT NULL))
                    UNION ALL
                    SELECT -t.soTien FROM dbo.ThanhToan t WITH (HOLDLOCK)
                    WHERE t.maNhanVien=? AND t.phuongThuc='TIEN_MAT' AND t.thoiGianHuy>=? AND t.thoiGianHuy<?
                      AND t.trangThai IN ('DA_HUY','DA_HOAN_TIEN')
                ) f
                """;
        try (var p = query(c, sql)) {
            for (int index : new int[]{1, 4}) {
                p.setString(index, employee);
                p.setTimestamp(index + 1, Timestamp.valueOf(start));
                p.setTimestamp(index + 2, Timestamp.valueOf(end));
            }
            try (var r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("Không đọc được tổng tiền mặt.");
                return r.getBigDecimal(1);
            }
        }
    }

    public void confirm(Connection c, String id, String account, boolean discrepancy, String note,
                        BigDecimal counted) throws SQLException {
        String sql = """
                UPDATE b SET trangThai='DA_BAN_GIAO', maTaiKhoanXacNhan=a.maTaiKhoan,
                             thoiGianXacNhan=SYSDATETIME(), ghiChuXacNhan=NULLIF(v.note,N''),
                             tienMatThucDem=v.counted,
                             coChenhLech=CASE WHEN v.discrepancy=1 OR b.tienMatDuKien<>v.counted
                                              THEN 1 ELSE b.coChenhLech END
                FROM dbo.BanGiaoCa b JOIN dbo.TaiKhoan a ON a.maNhanVien=b.maNguoiNhan
                CROSS JOIN (VALUES (CAST(? AS nvarchar(500)),CAST(? AS bit),CAST(? AS decimal(18,0))))
                           v(note,discrepancy,counted)
                WHERE b.maBanGiao=? AND a.maTaiKhoan=? AND b.maTaiKhoanTao<>a.maTaiKhoan
                  AND b.maNguoiGiao<>b.maNguoiNhan AND b.trangThai='CHO_BAN_GIAO'
                  AND ((b.tienMatDuKien IS NULL AND v.counted IS NULL) OR
                       (b.tienMatDuKien IS NOT NULL AND v.counted>=0))
                  AND (v.note<>N'' OR (b.coChenhLech=0 AND v.discrepancy=0
                       AND (b.tienMatDuKien IS NULL OR b.tienMatDuKien=v.counted))) AND
                """ + RECIPIENT_HAS_SHIFT;
        try (var p = query(c, sql)) {
            p.setNString(1, note);
            p.setBoolean(2, discrepancy);
            p.setBigDecimal(3, counted);
            p.setString(4, id);
            p.setString(5, account);
            requireOne(p, "Cần đúng người nhận còn phân công, số tiền thực đếm (ca lễ tân) và ghi chú nếu chênh lệch. Hãy tải lại.");
        }
    }

    public void cancel(Connection c, String id, String account, String reason) throws SQLException {
        try (var p = query(c, """
                UPDATE b SET trangThai='DA_HUY', maTaiKhoanHuy=a.maTaiKhoan,
                             thoiGianHuy=SYSDATETIME(), lyDoHuy=?
                FROM dbo.BanGiaoCa b JOIN dbo.TaiKhoan a ON a.maNhanVien=b.maNguoiGiao
                WHERE b.maBanGiao=? AND a.maTaiKhoan=? AND b.trangThai='CHO_BAN_GIAO'
                """)) {
            p.setNString(1, reason);
            p.setString(2, id);
            p.setString(3, account);
            requireOne(p, "Chỉ người giao được hủy bản đang chờ. Hãy tải lại.");
        }
    }

    public void audit(Connection c, String id, String account, String action) throws SQLException {
        try (var p = query(c, """
                INSERT INTO dbo.NhatKyThaoTac(loaiTacNhan,maTaiKhoan,chucNang,hanhDong,ketQua,doiTuong,maDoiTuong,noiDung)
                VALUES('ACCOUNT',?,N'BanGiaoCa',?,'SUCCESS','BanGiaoCa',?,N'Bàn giao ca')
                """)) {
            p.setString(1, account);
            p.setNString(2, action);
            p.setString(3, id);
            if (p.executeUpdate() != 1) throw new SQLException("Không ghi được nhật ký bàn giao.");
        }
    }

    private static LocalDateTime time(ResultSet r, String column) throws SQLException {
        var timestamp = r.getTimestamp(column);
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static PreparedStatement query(Connection c, String sql) throws SQLException {
        var p = c.prepareStatement(sql);
        p.setQueryTimeout(12);
        return p;
    }

    private static void requireOne(PreparedStatement statement, String message) throws SQLException {
        if (statement.executeUpdate() != 1) throw new IllegalArgumentException(message);
    }
}
