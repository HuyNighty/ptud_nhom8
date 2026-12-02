package com.quanlynhakhoa.dao.kho.cungung;

import com.quanlynhakhoa.dao.kho.quytrinh.TonKhoSql;
import java.sql.*;
import java.util.*;

public final class FefoKhoDao {
    private FefoKhoDao() { }
    public record Candidate(String lot, int stock) { }
    public record Allocation(int line, String lot, int quantity) { }
    private record RequestLine(int number, String medicine, String supply, int remaining) { }

    // Candidates are returned in FEFO order by SQL. Share the balance across request lines.
    public static List<Allocation> allocate(int line, int remaining, List<Candidate> ordered,
                                             Map<String,Integer> planned) {
        List<Allocation> result = new ArrayList<>();
        for (Candidate lot : ordered) {
            if (remaining <= 0) break;
            int recorded = planned.getOrDefault(lot.lot(), 0);
            int take = Math.min(remaining, Math.max(0, lot.stock() - recorded));
            if (take > 0) {
                result.add(new Allocation(line, lot.lot(), take));
                planned.put(lot.lot(), recorded + take);
                remaining -= take;
            }
        }
        return result;
    }

    public static List<Allocation> suggest(Connection con, String request) throws SQLException {
        List<RequestLine> lines = new ArrayList<>();
        try (PreparedStatement s = con.prepareStatement("""
                SELECT soThuTu,maThuoc,maVatTu,soLuongYeuCau-soLuongCapPhat
                FROM dbo.ChiTietYeuCauCapPhat WHERE maYeuCau=? AND soLuongYeuCau>soLuongCapPhat ORDER BY soThuTu
                """)) {
            s.setString(1, request);
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) lines.add(new RequestLine(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getInt(4)));
            }
        }
        String sql = """
                SELECT l.maLo,l.soLuongTon FROM dbo.LoHang l
                OUTER APPLY (
                    SELECT MIN(p.ngayNhap) AS ngayNhap
                    FROM dbo.ChiTietPhieuNhap d JOIN dbo.PhieuNhapKho p ON p.maPhieuNhap=d.maPhieuNhap
                    WHERE d.maLo=l.maLo AND p.loaiNhap='NHAP_NCC' AND p.trangThai='HOAN_TAT'
                ) receipt
                WHERE (l.maThuoc=? OR l.maVatTu=?) AND %s
                ORDER BY CASE WHEN l.hanSuDung IS NULL THEN 1 ELSE 0 END,l.hanSuDung,
                         CASE WHEN receipt.ngayNhap IS NULL THEN 1 ELSE 0 END,receipt.ngayNhap,l.maLo
                """.formatted(TonKhoSql.available("l"));
        List<Allocation> result = new ArrayList<>();
        Map<String,Integer> planned = new HashMap<>();
        try (PreparedStatement s = con.prepareStatement(sql)) {
            for (RequestLine line : lines) {
                s.setString(1, line.medicine());
                s.setString(2, line.supply());
                List<Candidate> lots = new ArrayList<>();
                try (ResultSet rs = s.executeQuery()) {
                    while (rs.next()) lots.add(new Candidate(rs.getString(1),rs.getInt(2)));
                }
                result.addAll(allocate(line.number(),line.remaining(),lots,planned));
            }
        }
        return List.copyOf(result);
    }

    public static List<String> history(Connection con, String request) throws SQLException {
        List<String> rows = new ArrayList<>();
        try (PreparedStatement s = con.prepareStatement("""
                SELECT maPhieuXuat,soThuTu,maLo,soLuong FROM dbo.PhanBoCapPhat
                WHERE maYeuCau=? ORDER BY maPhieuXuat,soThuTu,maLo
                """)) {
            s.setString(1,request);
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) rows.add(rs.getString(1)+" | dòng "+rs.getInt(2)+" | lô "+rs.getString(3)+" | SL "+rs.getInt(4));
            }
        }
        return rows;
    }
}
