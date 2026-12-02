package com.quanlynhakhoa.dao.kho.cungung;

import com.quanlynhakhoa.entity.PhieuXuatKho;
import com.quanlynhakhoa.entity.ChiTietPhieuXuat;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.kho.quytrinh.QuyTrinhKhoDao;
import com.quanlynhakhoa.dao.kho.quytrinh.TonKhoSql;
import com.quanlynhakhoa.model.kho.PhanBoLo;
import com.quanlynhakhoa.model.kho.DongYeuCauCungUng;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistence for the additive V6 request schema and existing V5 issue tables. */
public final class YeuCauCungUngDao {
    public List<Object[]> danhSachCuaToi(String accountId) throws SQLException {
        return queryList("WHERE y.maTaiKhoanTao=?", accountId);
    }

    public List<Object[]> danhSachChoKho() throws SQLException {
        return queryList("", null);
    }

    private List<Object[]> queryList(String filter, String accountId) throws SQLException {
        String sql = "SELECT TOP (200) y.maYeuCau,y.thoiGianTao,nv.hoTen,y.trangThai,y.lyDo,COUNT(d.soThuTu) "
                + "FROM dbo.YeuCauCapPhat y INNER JOIN dbo.NhanVien nv ON nv.maNhanVien=y.maNhanVienYeuCau "
                + "LEFT JOIN dbo.ChiTietYeuCauCapPhat d ON d.maYeuCau=y.maYeuCau "
                + (filter.isEmpty() ? "" : filter + " ")
                + "GROUP BY y.maYeuCau,y.thoiGianTao,nv.hoTen,y.trangThai,y.lyDo ORDER BY y.thoiGianTao DESC";
        List<Object[]> rows = new ArrayList<>();
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql)) {
            if (accountId != null) stmt.setString(1, accountId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[]{rs.getString(1), rs.getTimestamp(2), rs.getNString(3), rs.getString(4), rs.getNString(5), rs.getInt(6)});
                }
            }
        }
        return rows;
    }

    public List<Object[]> chiTiet(String requestId, String accountId, boolean manager) throws SQLException {
        String sql = "SELECT d.soThuTu,CASE WHEN d.maThuoc IS NULL THEN 'VATTU' ELSE 'THUOC' END AS loaiHang,"
                + "COALESCE(d.maThuoc,d.maVatTu) AS maHang,COALESCE(t.tenThuoc,v.tenVatTu) AS tenHang,"
                + "d.soLuongYeuCau,d.maLoCapPhat,d.soLuongCapPhat FROM dbo.YeuCauCapPhat y "
                + "INNER JOIN dbo.ChiTietYeuCauCapPhat d ON d.maYeuCau=y.maYeuCau "
                + "LEFT JOIN dbo.Thuoc t ON t.maThuoc=d.maThuoc LEFT JOIN dbo.VatTu v ON v.maVatTu=d.maVatTu "
                + "WHERE y.maYeuCau=?" + (manager ? "" : " AND y.maTaiKhoanTao=?") + " ORDER BY d.soThuTu";
        List<Object[]> rows = new ArrayList<>();
        try (Connection con = TeamDevConnection.open();
             PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setString(1, requestId);
            if (!manager) stmt.setString(2, accountId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[]{rs.getInt(1), rs.getString(2), rs.getString(3), rs.getNString(4), rs.getInt(5), rs.getString(6), rs.getInt(7)});
                }
            }
        }
        return rows;
    }

    public void taoYeuCau(Connection con, String accountId, String requestId, String reason, List<DongYeuCauCungUng> lines) throws SQLException {
        String employeeId = QuyTrinhKhoDao.layMaNhanVien(con, accountId);
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.YeuCauCapPhat "
                + "(maYeuCau,thoiGianTao,maNhanVienYeuCau,maTaiKhoanTao,lyDo,trangThai) VALUES (?,SYSUTCDATETIME(),?,?,?,'CHO_DUYET')")) {
            stmt.setString(1, requestId);
            stmt.setString(2, employeeId);
            stmt.setString(3, accountId);
            stmt.setNString(4, reason);
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietYeuCauCapPhat "
                + "(maYeuCau,soThuTu,maThuoc,maVatTu,soLuongYeuCau) VALUES (?,?,?,?,?)")) {
            short index = 1;
            for (DongYeuCauCungUng line : lines) {
                stmt.setString(1, requestId);
                stmt.setShort(2, index++);
                stmt.setString(3, "THUOC".equals(line.itemType()) ? line.itemCode() : null);
                stmt.setString(4, "VATTU".equals(line.itemType()) ? line.itemCode() : null);
                stmt.setInt(5, line.quantity());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
        QuyTrinhKhoDao.ghiNhatKy(con, accountId, "Tạo yêu cầu cấp phát", "YeuCauCapPhat", requestId);
    }

    public void duyet(Connection con, String accountId, String requestId) throws SQLException {
        try (PreparedStatement stmt = con.prepareStatement("UPDATE dbo.YeuCauCapPhat SET trangThai='DA_DUYET',maTaiKhoanXuLy=?,thoiGianXuLy=SYSUTCDATETIME() "
                + "WHERE maYeuCau=? AND trangThai='CHO_DUYET' AND maTaiKhoanTao<>?")) {
            stmt.setString(1, accountId);
            stmt.setString(2, requestId);
            stmt.setString(3, accountId);
            if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("Yêu cầu không còn chờ duyệt hoặc bạn không thể tự duyệt yêu cầu của mình.");
        }
        QuyTrinhKhoDao.ghiNhatKy(con, accountId, "Duyệt yêu cầu cấp phát", "YeuCauCapPhat", requestId);
    }

    public void tuChoi(Connection con, String accountId, String requestId, String reason) throws SQLException {
        try (PreparedStatement stmt = con.prepareStatement("UPDATE dbo.YeuCauCapPhat SET trangThai='TU_CHOI',maTaiKhoanXuLy=?,thoiGianXuLy=SYSUTCDATETIME(),ghiChuXuLy=? "
                + "WHERE maYeuCau=? AND trangThai='CHO_DUYET' AND maTaiKhoanTao<>?")) {
            stmt.setString(1, accountId);
            stmt.setNString(2, reason);
            stmt.setString(3, requestId);
            stmt.setString(4, accountId);
            if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("Yêu cầu không còn chờ duyệt hoặc bạn không thể tự từ chối yêu cầu của mình.");
        }
        QuyTrinhKhoDao.ghiNhatKy(con, accountId, "Từ chối yêu cầu cấp phát", "YeuCauCapPhat", requestId);
    }

    public boolean capPhat(Connection con, String accountId, String requestId, String voucherId,
                           String department, String receiver, String reason,
                           List<FefoKhoDao.Allocation> expected) throws SQLException {
        String employeeId = QuyTrinhKhoDao.layMaNhanVien(con, accountId);
        try (PreparedStatement s = con.prepareStatement("""
                SELECT trangThai,maTaiKhoanTao FROM dbo.YeuCauCapPhat WITH (UPDLOCK,HOLDLOCK)
                WHERE maYeuCau=? AND trangThai IN ('DA_DUYET','CAP_MOT_PHAN')
                """)) {
            s.setString(1,requestId);
            try (ResultSet rs=s.executeQuery()) {
                if(!rs.next() || accountId.equals(rs.getString(2)))
                    throw new IllegalArgumentException("Yêu cầu chưa được duyệt, đã cấp đủ hoặc do bạn tạo.");
            }
        }
        var plan=FefoKhoDao.suggest(con,requestId);
        if(plan.isEmpty() || !plan.equals(expected))
            throw new IllegalArgumentException("Phân bổ đã thay đổi hoặc không còn tồn. Hãy tải lại gợi ý FEFO.");
        Map<String,Integer> qtyByLot=new java.util.TreeMap<>();
        for(var allocation:plan) qtyByLot.merge(allocation.lot(),allocation.quantity(),Math::addExact);
        for(String lot:qtyByLot.keySet()) {
            TonKhoSql.lockLot(con,lot);
            TonKhoSql.requireUnlocked(con,lot);
        }
        if(!FefoKhoDao.suggest(con,requestId).equals(plan))
            throw new IllegalArgumentException("Tồn kho đã đổi. Hãy tải lại gợi ý FEFO.");
        for(var entry:qtyByLot.entrySet()) {
            try (PreparedStatement s=con.prepareStatement("""
                    UPDATE l SET soLuongTon=l.soLuongTon-? FROM dbo.LoHang l
                    WHERE l.maLo=? AND l.soLuongTon>=? AND
                    """+TonKhoSql.usableExpiry("l"))) {
                s.setInt(1,entry.getValue());
                s.setString(2,entry.getKey());
                s.setInt(3,entry.getValue());
                if(s.executeUpdate()!=1) throw new IllegalArgumentException("Lô không đủ tồn hoặc đã hết hạn.");
            }
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.PhieuXuatKho (maPhieuXuat,ngayXuat,boPhanNhan,nguoiNhan,lyDo,trangThai,maNhanVien) VALUES (?,?,?,?,?,'HOAN_TAT',?)")) {
            PhieuXuatKho phieu = new PhieuXuatKho(voucherId, LocalDateTime.now(), department,
                    receiver, reason, "HOAN_TAT", employeeId);
            stmt.setString(1, phieu.getMaPhieuXuat());
            stmt.setTimestamp(2, Timestamp.valueOf(phieu.getNgayXuat()));
            stmt.setNString(3, phieu.getBoPhanNhan());
            stmt.setNString(4, phieu.getNguoiNhan());
            stmt.setNString(5, phieu.getLyDo());
            stmt.setString(6, phieu.getMaNhanVien());
            stmt.executeUpdate();
        }
        try (PreparedStatement stmt = con.prepareStatement("INSERT INTO dbo.ChiTietPhieuXuat (maPhieuXuat,maLo,soLuong) VALUES (?,?,?)")) {
            for (Map.Entry<String, Integer> entry : qtyByLot.entrySet()) {
                ChiTietPhieuXuat chiTiet = new ChiTietPhieuXuat(voucherId, entry.getKey(), entry.getValue());
                stmt.setString(1, chiTiet.getMaPhieuXuat());
                stmt.setString(2, chiTiet.getMaLo());
                stmt.setInt(3, chiTiet.getSoLuong());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
        try (PreparedStatement allocation=con.prepareStatement("""
                INSERT dbo.PhanBoCapPhat(maYeuCau,soThuTu,maPhieuXuat,maLo,soLuong) VALUES(?,?,?,?,?)
                """); PreparedStatement progress=con.prepareStatement("""
                UPDATE dbo.ChiTietYeuCauCapPhat SET soLuongCapPhat=soLuongCapPhat+?,maLoCapPhat=?
                WHERE maYeuCau=? AND soThuTu=? AND soLuongYeuCau-soLuongCapPhat>=?
                """)) {
            for(var line:plan) {
                allocation.setString(1,requestId);
                allocation.setInt(2,line.line());
                allocation.setString(3,voucherId);
                allocation.setString(4,line.lot());
                allocation.setInt(5,line.quantity());
                if(allocation.executeUpdate()!=1) throw new SQLException("Không ghi được phân bổ thực tế.");
                progress.setInt(1,line.quantity());
                progress.setString(2,line.lot());
                progress.setString(3,requestId);
                progress.setInt(4,line.line());
                progress.setInt(5,line.quantity());
                if(progress.executeUpdate()!=1) throw new IllegalArgumentException("Số lượng yêu cầu đã thay đổi.");
            }
        }
        boolean partial;
        try (PreparedStatement s=con.prepareStatement("""
                SELECT 1 FROM dbo.ChiTietYeuCauCapPhat WHERE maYeuCau=? AND soLuongYeuCau>soLuongCapPhat
                """)) {
            s.setString(1,requestId);
            try(ResultSet rs=s.executeQuery()){partial=rs.next();}
        }
        try (PreparedStatement s=con.prepareStatement("""
                UPDATE dbo.YeuCauCapPhat SET trangThai=?,maTaiKhoanXuLy=?,thoiGianXuLy=SYSUTCDATETIME(),maPhieuXuat=?
                WHERE maYeuCau=? AND trangThai IN ('DA_DUYET','CAP_MOT_PHAN')
                """)) {
            s.setString(1,partial?"CAP_MOT_PHAN":"DA_CAP_PHAT");
            s.setString(2,accountId);
            s.setString(3,voucherId);
            s.setString(4,requestId);
            if(s.executeUpdate()!=1) throw new SQLException("Không cập nhật được trạng thái cấp phát.");
        }
        QuyTrinhKhoDao.ghiNhatKy(con,accountId,"Cấp phát FEFO","PhieuXuatKho",voucherId);
        return partial;
    }
}
