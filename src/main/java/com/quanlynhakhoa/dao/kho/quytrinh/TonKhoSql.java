package com.quanlynhakhoa.dao.kho.quytrinh;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

/** Used by inventory transactions to serialize changes on the same lot. */
public final class TonKhoSql {
    public static final String TODAY = "CONVERT(date,SYSDATETIME())";
    private TonKhoSql() { }

    public record Lot(int stock, LocalDate expiry, LocalDate today) { }

    public static String unlocked(String lotAlias) {
        return "NOT EXISTS (SELECT 1 FROM dbo.ChiTietDieuChinhKho dck "
                + "JOIN dbo.PhieuDieuChinhKho pck ON pck.maPhieu=dck.maPhieu "
                + "WHERE dck.maLo=" + lotAlias + ".maLo AND pck.loai='KIEM_KE' AND pck.trangThai='CHO_DUYET')";
    }

    public static String usableExpiry(String lotAlias) {
        return "(" + lotAlias + ".hanSuDung>" + TODAY + " OR (" + lotAlias
                + ".hanSuDung IS NULL AND " + lotAlias + ".maThuoc IS NULL))";
    }

    public static String available(String lotAlias) {
        return lotAlias + ".soLuongTon>0 AND " + usableExpiry(lotAlias) + " AND " + unlocked(lotAlias);
    }

    public static int expirationDays(Connection con) throws SQLException {
        try (PreparedStatement s = con.prepareStatement(
                "SELECT TRY_CONVERT(int,giaTri) FROM dbo.ThamSoHeThong WHERE ten='SO_NGAY_CANH_BAO_HSD'");
             ResultSet rs = s.executeQuery()) {
            if (rs.next()) {
                int days = rs.getInt(1);
                if (days >= 1 && days <= 3650) return days;
            }
            return 30;
        }
    }

    public static Lot lockLot(Connection con, String lot) throws SQLException {
        try (PreparedStatement s = con.prepareStatement("""
                SELECT soLuongTon,hanSuDung,CONVERT(date,SYSDATETIME())
                FROM dbo.LoHang WITH (UPDLOCK,HOLDLOCK) WHERE maLo=?
                """)) {
            s.setString(1, lot);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Không tìm thấy lô " + lot + ".");
                var expiry = rs.getDate(2);
                return new Lot(rs.getInt(1), expiry == null ? null : expiry.toLocalDate(), rs.getDate(3).toLocalDate());
            }
        }
    }

    /** Check after lockLot in the same transaction, before changing stock. */
    public static void requireUnlocked(Connection con, String lot) throws SQLException {
        try (PreparedStatement s = con.prepareStatement("SELECT 1 FROM dbo.LoHang l WHERE l.maLo=? AND " + unlocked("l"))) {
            s.setString(1, lot);
            try (ResultSet rs = s.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Lô " + lot + " đang kiểm kê, chưa thể thay đổi tồn.");
            }
        }
    }
}
