package com.quanlynhakhoa.dao.dieutri;

import java.sql.Connection;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import com.quanlynhakhoa.model.dieutri.KeHoachDieuTriDaThayDoiException;
import com.quanlynhakhoa.entity.KeHoachDieuTri;
import com.quanlynhakhoa.entity.ChiTietDieuTri;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** JDBC layer for V5 KeHoachDieuTri and ChiTietDieuTri. */
public final class KeHoachDieuTriDao {
    public List<Object[]> danhSach(Connection con) throws SQLException {
        String sql="SELECT TOP (300) k.maKeHoach,k.maHoSo,b.maBenhNhan,b.hoTen,k.maPhieuKham,k.ngayLap,k.mucTieu,k.trangThai,nv.hoTen "
                +"FROM dbo.KeHoachDieuTri k INNER JOIN dbo.HoSoBenhAn h ON h.maHoSo=k.maHoSo "
                +"INNER JOIN dbo.BenhNhan b ON b.maBenhNhan=h.maBenhNhan INNER JOIN dbo.NhanVien nv ON nv.maNhanVien=k.maNhanVien "
                +"ORDER BY k.ngayLap DESC,k.maKeHoach DESC";
        return query(con,sql,9);
    }
    public List<Object[]> chiTiet(Connection con,String planId)throws SQLException{
        String sql="SELECT d.maChiTiet,d.maDichVu,v.tenDichVu,d.viTriRang,d.ngayDuKien,d.ngayThucHien,d.ketQua,d.trangThai,nv.hoTen,d.ghiChu, d.donGiaChot, "
                +"CASE WHEN d.trangThai='CHO_DONG_Y' THEN v.donGia END "
                +"FROM dbo.ChiTietDieuTri d INNER JOIN dbo.DichVu v ON v.maDichVu=d.maDichVu LEFT JOIN dbo.NhanVien nv ON nv.maNhanVien=d.maNhanVienThucHien "
                +"WHERE d.maKeHoach=? ORDER BY d.ngayDuKien,d.maChiTiet";
        List<Object[]> rows=new ArrayList<>();
        try(PreparedStatement stmt=con.prepareStatement(sql)){stmt.setString(1,planId);
            try(ResultSet rs=stmt.executeQuery()) {
                while (rs.next())
                    rows.add(new Object[]{rs.getInt(1), rs.getString(2), rs.getNString(3), rs.getNString(4), rs.getDate(5), rs.getDate(6), rs.getNString(7), rs.getString(8), rs.getNString(9), rs.getNString(10), rs.getBigDecimal(11), rs.getBigDecimal(12)});
            }
        }
        return rows;
    }
    public void taoKeHoach(Connection con,String accountId,String planId,String chartId,String visitId,LocalDate date,String goal)throws SQLException{
        String employee=HoTroSqlKeHoachDieuTri.layMaNhanVien(con,accountId);
        if(visitId!=null){
            try(PreparedStatement stmt=con.prepareStatement("SELECT 1 FROM dbo.PhieuKham WITH (UPDLOCK,HOLDLOCK) WHERE maPhieuKham=? AND maHoSo=? AND trangThai<>'DA_HUY'")){
                stmt.setString(1,visitId);
                stmt.setString(2,chartId);
                try(ResultSet rs=stmt.executeQuery()){
                    if(!rs.next())throw new IllegalArgumentException("Phiếu khám không thuộc hồ sơ bệnh án đã chọn.");
                }
            }
        }
        if(visitId!=null)try(PreparedStatement guard=con.prepareStatement("SELECT maHoaDon FROM dbo.HoaDon WITH (UPDLOCK,HOLDLOCK) WHERE maPhieuKham=? AND trangThai<>'DA_HUY'")){
            guard.setQueryTimeout(15);guard.setString(1,visitId);
            try(ResultSet rows=guard.executeQuery()){if(rows.next())throw new IllegalArgumentException("Lượt khám đã chốt hóa đơn. Tạo lượt khám mới để bổ sung điều trị.");}
        }
        String existingPlan = "SELECT 1 FROM dbo.KeHoachDieuTri WITH (UPDLOCK,HOLDLOCK) "
                + "WHERE maHoSo=? AND trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')";
        try (PreparedStatement stmt = con.prepareStatement(existingPlan)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, chartId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) throw new IllegalArgumentException("Hồ sơ đã có kế hoạch đang mở.");
            }
        }
        try(PreparedStatement stmt=con.prepareStatement("INSERT INTO dbo.KeHoachDieuTri(maKeHoach,maHoSo,maPhieuKham,ngayLap,mucTieu,trangThai,maNhanVien) VALUES (?,?,?,?,?,'CHO_DONG_Y',?)")){
            KeHoachDieuTri keHoach = new KeHoachDieuTri(planId, chartId, visitId, date, goal,
                    "CHO_DONG_Y", employee, null);
            stmt.setString(1,keHoach.getMaKeHoach());
            stmt.setString(2,keHoach.getMaHoSo());
            stmt.setString(3,keHoach.getMaPhieuKham());
            stmt.setDate(4,Date.valueOf(keHoach.getNgayLap()));
            stmt.setNString(5,keHoach.getMucTieu());
            stmt.setString(6,keHoach.getMaNhanVien());
            stmt.executeUpdate();
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Tạo kế hoạch điều trị","KeHoachDieuTri",planId);
    }
    public void themChiTiet(Connection con,String accountId,String planId,String serviceId,String tooth,LocalDate planned,String note)throws SQLException{
        String sql="INSERT INTO dbo.ChiTietDieuTri(maKeHoach,maDichVu,viTriRang,ngayDuKien,trangThai,ghiChu) "
                +"SELECT ?,?,?,?,'CHO_DONG_Y',? WHERE EXISTS(SELECT 1 FROM dbo.KeHoachDieuTri WHERE maKeHoach=? AND trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')) "
                +"AND EXISTS(SELECT 1 FROM dbo.DichVu WHERE maDichVu=? AND dangApDung=1)";
        try(PreparedStatement stmt=con.prepareStatement(sql)){
            ChiTietDieuTri chiTiet = new ChiTietDieuTri(0, planId, serviceId, tooth, planned,
                    null, null, "CHO_DONG_Y", null, note);
            stmt.setString(1,chiTiet.getMaKeHoach());
            stmt.setString(2,chiTiet.getMaDichVu());
            stmt.setNString(3,chiTiet.getViTriRang());
            stmt.setDate(4,Date.valueOf(chiTiet.getNgayDuKien()));
            stmt.setNString(5,chiTiet.getGhiChu());
            stmt.setString(6,chiTiet.getMaKeHoach());
            stmt.setString(7,chiTiet.getMaDichVu());
            if(stmt.executeUpdate()!=1)throw new IllegalArgumentException("Kế hoạch đã đóng hoặc dịch vụ không còn áp dụng.");
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Thêm bước điều trị","ChiTietDieuTri",planId);
    }
    public void doiNgayDuKien(Connection con, String accountId, int detailId, LocalDate planned) throws SQLException {
        String sql = """
                UPDATE d SET ngayDuKien=?
                FROM dbo.ChiTietDieuTri d JOIN dbo.KeHoachDieuTri k ON k.maKeHoach=d.maKeHoach
                WHERE d.maChiTiet=? AND d.trangThai IN ('CHO_DONG_Y','CHUA_THUC_HIEN') AND k.trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')
                """;
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setQueryTimeout(10);
            stmt.setDate(1, Date.valueOf(planned));
            stmt.setInt(2, detailId);
            if (stmt.executeUpdate() != 1) {
                throw new IllegalArgumentException("Chỉ đổi ngày cho hạng mục đang chờ thực hiện.");
            }
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con, accountId, "Đổi ngày dự kiến", "ChiTietDieuTri",
                String.valueOf(detailId), planned.toString());
    }

    public void hoanThanhBuoc(Connection con,String accountId,int detailId,LocalDate actual,String result)throws SQLException{
        String employee=HoTroSqlKeHoachDieuTri.layMaNhanVien(con,accountId);
        String sql="UPDATE d SET d.trangThai='DA_THUC_HIEN',d.ngayThucHien=?,d.ketQua=?,d.maNhanVienThucHien=? FROM dbo.ChiTietDieuTri d "
                +"INNER JOIN dbo.KeHoachDieuTri k ON k.maKeHoach=d.maKeHoach WHERE d.maChiTiet=? AND d.trangThai='CHUA_THUC_HIEN' AND k.trangThai='DANG_THUC_HIEN' AND k.ngayLap<=?";
        try(PreparedStatement stmt=con.prepareStatement(sql)){
            stmt.setDate(1,Date.valueOf(actual));
            stmt.setNString(2,result);
            stmt.setString(3,employee);
            stmt.setInt(4,detailId);
            stmt.setDate(5,Date.valueOf(actual));
            if(stmt.executeUpdate()!=1)throw new IllegalArgumentException("Bước điều trị không còn ở trạng thái chờ thực hiện.");
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Hoàn thành bước điều trị","ChiTietDieuTri",String.valueOf(detailId));
    }
    public void huyBuoc(Connection con,String accountId,int detailId,String reason)throws SQLException{
        String sql="UPDATE d SET d.trangThai='DA_HUY' FROM dbo.ChiTietDieuTri d INNER JOIN dbo.KeHoachDieuTri k ON k.maKeHoach=d.maKeHoach "
                +"WHERE d.maChiTiet=? AND d.trangThai IN ('CHO_DONG_Y','CHUA_THUC_HIEN') AND k.trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')";
        try(PreparedStatement stmt=con.prepareStatement(sql)){
            stmt.setInt(1,detailId);
            if(stmt.executeUpdate()!=1)throw new IllegalArgumentException("Bước điều trị không còn ở trạng thái chờ thực hiện.");
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Hủy bước điều trị","ChiTietDieuTri",String.valueOf(detailId),reason);
    }
    public void hoanThanhKeHoach(Connection con,String accountId,String planId)throws SQLException{
        String sql="UPDATE k SET trangThai='HOAN_THANH' FROM dbo.KeHoachDieuTri k WHERE k.maKeHoach=? AND k.trangThai='DANG_THUC_HIEN' "
                +"AND EXISTS(SELECT 1 FROM dbo.ChiTietDieuTri d WHERE d.maKeHoach=k.maKeHoach AND d.trangThai='DA_THUC_HIEN') "
                +"AND NOT EXISTS(SELECT 1 FROM dbo.ChiTietDieuTri d WHERE d.maKeHoach=k.maKeHoach AND d.trangThai IN ('CHO_DONG_Y','CHUA_THUC_HIEN'))";
        try(PreparedStatement stmt=con.prepareStatement(sql)){
            stmt.setString(1,planId);
            if(stmt.executeUpdate()!=1)throw new IllegalArgumentException("Cần ít nhất một bước đã hoàn thành và không còn bước chờ trước khi hoàn tất kế hoạch.");
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Hoàn tất kế hoạch điều trị","KeHoachDieuTri",planId);
    }
    public void huyKeHoach(Connection con,String accountId,String planId,String reason)throws SQLException{
        try(PreparedStatement stmt=con.prepareStatement("UPDATE dbo.KeHoachDieuTri SET trangThai='DA_HUY',lyDoHuy=? WHERE maKeHoach=? AND trangThai='DANG_THUC_HIEN'")){
            stmt.setNString(1,reason);
            stmt.setString(2,planId);
            if(stmt.executeUpdate()!=1)throw new IllegalArgumentException("Chỉ có thể hủy kế hoạch đang thực hiện.");
        }
        huyBuocChuaThucHien(con, planId);
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con,accountId,"Hủy kế hoạch điều trị","KeHoachDieuTri",planId);
    }

    public void tuChoiDieuTri(Connection con, String accountId, String planId, String reason) throws SQLException {
        String sql = """
                UPDATE dbo.KeHoachDieuTri SET trangThai='TU_CHOI',lyDoHuy=?
                WHERE maKeHoach=? AND trangThai='CHO_DONG_Y'
                """;
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setQueryTimeout(10);
            stmt.setNString(1, reason);
            stmt.setString(2, planId);
            if (stmt.executeUpdate() != 1) {
                throw new IllegalArgumentException("Chỉ ghi nhận từ chối trên kế hoạch đang chờ đồng ý.");
            }
        }
        huyBuocChuaThucHien(con, planId);
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con, accountId, "Bệnh nhân từ chối điều trị", "KeHoachDieuTri",
                planId, reason);
    }

    private void huyBuocChuaThucHien(Connection con, String planId) throws SQLException {
        String sql = """
                UPDATE dbo.ChiTietDieuTri SET trangThai='DA_HUY'
                WHERE maKeHoach=? AND trangThai IN ('CHO_DONG_Y','CHUA_THUC_HIEN')
                """;
        try (PreparedStatement stmt = con.prepareStatement(sql)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, planId);
            stmt.executeUpdate();
        }
    }

    public void dongYDieuTri(Connection con, String accountId, String planId,
                             Map<Integer, BigDecimal> quotedPrices) throws SQLException {
        String invoice = """
                SELECT maHoaDon FROM dbo.HoaDon WITH (UPDLOCK,HOLDLOCK)
                WHERE maPhieuKham=(SELECT maPhieuKham FROM dbo.KeHoachDieuTri WHERE maKeHoach=?)
                    AND trangThai<>'DA_HUY'
                """;
        try (PreparedStatement stmt = con.prepareStatement(invoice)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, planId);
            try (ResultSet rows = stmt.executeQuery()) {
                if (rows.next()) throw new IllegalArgumentException("Lượt khám đã chốt hóa đơn.");
            }
        }

        String proposals = """
                SELECT d.maChiTiet,v.donGia,v.dangApDung
                FROM dbo.ChiTietDieuTri d
                JOIN dbo.DichVu v WITH (HOLDLOCK) ON v.maDichVu=d.maDichVu
                JOIN dbo.KeHoachDieuTri k ON k.maKeHoach=d.maKeHoach
                WHERE d.maKeHoach=? AND d.trangThai='CHO_DONG_Y'
                    AND k.trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')
                """;
        Map<Integer, BigDecimal> currentPrices = new HashMap<>();
        try (PreparedStatement stmt = con.prepareStatement(proposals)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, planId);
            try (ResultSet rows = stmt.executeQuery()) {
                while (rows.next()) {
                    if (!rows.getBoolean(3)) {
                        throw new KeHoachDieuTriDaThayDoiException("Dịch vụ đã ngừng áp dụng. Hãy kiểm tra và hủy hạng mục đó.");
                    }
                    currentPrices.put(rows.getInt(1), rows.getBigDecimal(2));
                }
            }
        }
        if (currentPrices.isEmpty() || !currentPrices.equals(quotedPrices)) {
            throw new KeHoachDieuTriDaThayDoiException("Hạng mục hoặc giá đã thay đổi. Hãy xem lại giá trước khi xác nhận.");
        }

        String freeze = """
                UPDATE d SET d.donGiaChot=v.donGia,d.trangThai='CHUA_THUC_HIEN'
                FROM dbo.ChiTietDieuTri d JOIN dbo.DichVu v ON v.maDichVu=d.maDichVu
                WHERE d.maKeHoach=? AND d.trangThai='CHO_DONG_Y' AND d.donGiaChot IS NULL
                """;
        try (PreparedStatement stmt = con.prepareStatement(freeze)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, planId);
            if (stmt.executeUpdate() != currentPrices.size()) {
                throw new KeHoachDieuTriDaThayDoiException("Hạng mục đã thay đổi. Hãy tải lại kế hoạch.");
            }
        }
        String activate = """
                UPDATE dbo.KeHoachDieuTri SET trangThai='DANG_THUC_HIEN'
                WHERE maKeHoach=? AND trangThai IN ('CHO_DONG_Y','DANG_THUC_HIEN')
                """;
        try (PreparedStatement stmt = con.prepareStatement(activate)) {
            stmt.setQueryTimeout(10);
            stmt.setString(1, planId);
            if (stmt.executeUpdate() != 1) {
                throw new KeHoachDieuTriDaThayDoiException("Kế hoạch đã thay đổi. Hãy tải lại.");
            }
        }
        HoTroSqlKeHoachDieuTri.ghiNhatKy(con, accountId, "Bệnh nhân đồng ý điều trị", "KeHoachDieuTri",
                planId, "Số hạng mục chốt giá: " + currentPrices.size());
    }

    private List<Object[]> query(Connection con,String sql,int width)throws SQLException{List<Object[]> rows=new ArrayList<>();
        try(PreparedStatement stmt=con.prepareStatement(sql);
            ResultSet rs=stmt.executeQuery()){
            while(rs.next()){
                Object[] row=new Object[width];
                for(int i=0;i<width;i++)
                    row[i]=rs.getObject(i+1);
                rows.add(row);
            }
        }
        return rows;
    }
}
