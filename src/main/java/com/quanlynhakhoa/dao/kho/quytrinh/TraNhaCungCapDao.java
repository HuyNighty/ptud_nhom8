package com.quanlynhakhoa.dao.kho.quytrinh;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import java.sql.*;
import java.util.*;

public final class TraNhaCungCapDao {
    public List<Object[]> suppliers() throws SQLException {
        return read("SELECT maNhaCungCap,tenNhaCungCap FROM dbo.NhaCungCap ORDER BY tenNhaCungCap,maNhaCungCap",2);
    }

    private static final String RETURNED = """
            SELECT COALESCE(SUM(CONVERT(bigint,x.soLuong)),0)
            FROM dbo.TraNhaCungCap tr JOIN dbo.ChiTietPhieuXuat x ON x.maPhieuXuat=tr.maPhieuXuat AND x.maLo=tr.maLo
            WHERE tr.maPhieuNhapGoc=d.maPhieuNhap AND tr.maLo=d.maLo
            """;
    private static final String ORIGINAL = """
            FROM dbo.ChiTietPhieuNhap d JOIN dbo.PhieuNhapKho p ON p.maPhieuNhap=d.maPhieuNhap
            JOIN dbo.LoHang l ON l.maLo=d.maLo AND l.maNhaCungCap=p.maNhaCungCap
            CROSS APPLY (
            """ + RETURNED + ") returned(qty) WHERE p.loaiNhap='NHAP_NCC' AND p.trangThai='HOAN_TAT' AND p.maNhaCungCap=?";

    public List<Object[]> lots(String supplier) throws SQLException {
        return read("""
                SELECT TOP (200) p.maPhieuNhap,d.maLo,l.soLo,COALESCE(l.maThuoc,l.maVatTu),
                                 l.soLuongTon,d.soLuong,returned.qty
                """ + ORIGINAL + " ORDER BY p.ngayNhap DESC,d.maLo",7,supplier);
    }

    public List<Object[]> history() throws SQLException {
        return read("""
                SELECT TOP (200) p.maPhieuXuat,p.ngayXuat,n.tenNhaCungCap,tr.maPhieuNhapGoc,tr.maLo,d.soLuong,p.lyDo
                FROM dbo.TraNhaCungCap tr JOIN dbo.PhieuXuatKho p ON p.maPhieuXuat=tr.maPhieuXuat
                JOIN dbo.ChiTietPhieuXuat d ON d.maPhieuXuat=tr.maPhieuXuat AND d.maLo=tr.maLo
                JOIN dbo.PhieuNhapKho g ON g.maPhieuNhap=tr.maPhieuNhapGoc
                JOIN dbo.NhaCungCap n ON n.maNhaCungCap=g.maNhaCungCap
                ORDER BY p.ngayXuat DESC,p.maPhieuXuat DESC
                """,7);
    }

    public void save(Connection con, String account, String id, String supplier, String original,
                     String lot, int quantity, String reason) throws SQLException {
        String employee=QuyTrinhKhoDao.layMaNhanVien(con,account);
        var current=TonKhoSql.lockLot(con,lot);
        TonKhoSql.requireUnlocked(con,lot);
        if(quantity<=0 || quantity>current.stock())
            throw new IllegalArgumentException("Số trả phải dương và không vượt tồn vật lý.");
        try(PreparedStatement s=con.prepareStatement("SELECT d.soLuong,returned.qty "+ORIGINAL+" AND p.maPhieuNhap=? AND d.maLo=?")) {
            bind(s,supplier,original,lot);
            try(ResultSet rs=s.executeQuery()) {
                if(!rs.next()) throw new IllegalArgumentException("Phiếu nhập, nhà cung cấp và lô không khớp.");
                if(quantity>rs.getInt(1)-rs.getLong(2)) throw new IllegalArgumentException("Số trả vượt phần còn lại của phiếu nhập gốc.");
            }
        }
        try(PreparedStatement s=con.prepareStatement("UPDATE dbo.LoHang SET soLuongTon=soLuongTon-? WHERE maLo=? AND soLuongTon>=?")) {
            s.setInt(1,quantity); s.setString(2,lot); s.setInt(3,quantity); write(s);
        }
        try(PreparedStatement s=con.prepareStatement("""
                INSERT dbo.PhieuXuatKho(maPhieuXuat,ngayXuat,boPhanNhan,lyDo,trangThai,maNhanVien)
                VALUES(?,SYSDATETIME(),N'Trả nhà cung cấp',?,'HOAN_TAT',?)
                """)) {
            s.setString(1,id); s.setNString(2,reason); s.setString(3,employee); write(s);
        }
        try(PreparedStatement s=con.prepareStatement("INSERT dbo.ChiTietPhieuXuat(maPhieuXuat,maLo,soLuong) VALUES(?,?,?)")) {
            bind(s,id,lot); s.setInt(3,quantity); write(s);
        }
        try(PreparedStatement s=con.prepareStatement("INSERT dbo.TraNhaCungCap(maPhieuXuat,maPhieuNhapGoc,maLo) VALUES(?,?,?)")) {
            bind(s,id,original,lot); write(s);
        }
        QuyTrinhKhoDao.ghiNhatKy(con,account,"Trả nhà cung cấp","PhieuXuatKho",id);
    }

    private static void write(PreparedStatement s) throws SQLException {
        if(s.executeUpdate()!=1) throw new SQLException("Không ghi được chứng từ hoặc tồn kho.");
    }

    private static void bind(PreparedStatement s,String... values) throws SQLException {
        for(int i=0;i<values.length;i++) s.setString(i+1,values[i]);
    }

    private static List<Object[]> read(String sql,int columns,String... values) throws SQLException {
        List<Object[]> result=new ArrayList<>();
        try(Connection con=TeamDevConnection.open(); PreparedStatement stmt=con.prepareStatement(sql)) {
            bind(stmt,values);
            try(ResultSet rs=stmt.executeQuery()) {
                while(rs.next()) {
                    Object[] row=new Object[columns];
                    for(int i=0;i<columns;i++) row[i]=rs.getObject(i+1);
                    result.add(row);
                }
            }
        }
        return result;
    }
}
