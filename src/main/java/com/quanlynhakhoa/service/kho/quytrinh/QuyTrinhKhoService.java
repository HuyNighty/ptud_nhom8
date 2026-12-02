package com.quanlynhakhoa.service.kho.quytrinh;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.dao.kho.quytrinh.QuyTrinhKhoDao;
import com.quanlynhakhoa.dao.kho.quytrinh.TraNhaCungCapDao;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Permission, validation and transaction boundary for inventory workflows. */
public final class QuyTrinhKhoService {
    private final DesktopSession session;
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());
    private final QuyTrinhKhoDao dao = new QuyTrinhKhoDao();

    private final TraNhaCungCapDao traNhaCungCap = new TraNhaCungCapDao();

    public List<Object[]> nhaCungCapTraHang() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return traNhaCungCap.suppliers();
    }

    public List<Object[]> loNhapTuNhaCungCap(String supplier) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        checkCode(supplier, "Mã nhà cung cấp");
        return traNhaCungCap.lots(norm(supplier));
    }

    public List<Object[]> lichSuTraNhaCungCap() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return traNhaCungCap.history();
    }

    public void traNhaCungCap(String id, String supplier, String receipt, String lot, int quantity,
                              String reason) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(id, "Mã phiếu trả");
        checkCode(supplier, "Mã nhà cung cấp");
        checkCode(receipt, "Mã phiếu nhập gốc");
        checkCode(lot, "Mã lô");
        if (quantity <= 0) throw new IllegalArgumentException("Số lượng trả phải lớn hơn 0.");
        required(reason, 300, "Lý do trả");
        transaction(con -> {
            authorization.requireCurrent(session, Quyen.INVENTORY_MANAGE, con);
            traNhaCungCap.save(con, session.accountId(), norm(id), norm(supplier), norm(receipt),
                    norm(lot), quantity, reason.trim());
        });
    }

    public QuyTrinhKhoService(DesktopSession session) {
        if (session == null) throw new IllegalArgumentException("Cần phiên đăng nhập.");
        this.session = session;
    }

    public List<Object[]> danhSachNhap() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return dao.danhSachNhap();
    }

    public List<Object[]> danhSachXuat() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return dao.danhSachXuat();
    }

    public List<Object[]> danhSachKiemKe() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return dao.danhSachKiemKe();
    }

    public List<Object[]> timPhieuXuatGoc(String tuKhoa) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        String maPhieu = norm(tuKhoa);
        if (!maPhieu.isEmpty()) checkCode(maPhieu, "Mã phiếu xuất");
        return dao.timPhieuXuatGoc(maPhieu);
    }

    public List<Object[]> loCoTheHoanTra(String maXuat) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        checkCode(maXuat, "Mã phiếu xuất");
        return dao.loCoTheHoanTra(maXuat);
    }

    public List<Object[]> danhSachHoanTra() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return dao.danhSachHoanTra();
    }

    public List<Object[]> chiTietHoanTra(String maPhieu) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        checkCode(maPhieu, "Mã phiếu hoàn trả");
        return dao.chiTietHoanTra(maPhieu);
    }

    public boolean coQuyenHoanTra() {
        return authorization.can(session, Quyen.INVENTORY_MANAGE);
    }

    public void hoanTra(String maPhieu, String maXuat, String maLo, int soLuong, String lyDo,
                        boolean nguyenNiemPhongVaKhongHuHong) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu hoàn trả");
        checkCode(maXuat, "Mã phiếu xuất gốc");
        checkCode(maLo, "Mã lô");
        if (soLuong <= 0) throw new IllegalArgumentException("Số lượng hoàn trả phải lớn hơn 0.");
        required(lyDo, 300, "Lý do hoàn trả");
        if (!nguyenNiemPhongVaKhongHuHong) {
            throw new IllegalArgumentException("Chỉ nhận hàng còn nguyên niêm phong và không hư hỏng. Vui lòng xác nhận đã kiểm tra.");
        }
        transaction(con -> {
            authorization.requireCurrent(session, Quyen.INVENTORY_MANAGE, con);
            dao.taoPhieuHoanTra(con, session.accountId(), norm(maPhieu), maXuat, maLo, soLuong, lyDo.trim());
        });
    }

    public void taoPhieuNhap(String maPhieu, String maLo, String soLo, String maNcc, String loaiHang,
                             String maHang, LocalDate ngaySanXuat, LocalDate hanSuDung, int soLuong, long donGia, String ghiChu) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu nhập");
        checkCode(maLo, "Mã lô");
        checkCode(maNcc, "Mã nhà cung cấp");
        checkCode(maHang, "Mã mặt hàng");
        if (soLo == null || soLo.isBlank() || soLo.trim().length() > 30) throw new IllegalArgumentException("Số lô bắt buộc, tối đa 30 ký tự.");
        if (!"THUOC".equals(loaiHang) && !"VATTU".equals(loaiHang)) throw new IllegalArgumentException("Chọn loại hàng hợp lệ.");
        if (soLuong <= 0 || donGia < 0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0; đơn giá không được âm.");
        optional(ghiChu, 300, "Ghi chú");
        if (ngaySanXuat != null && hanSuDung != null && !hanSuDung.isAfter(ngaySanXuat)) throw new IllegalArgumentException("Hạn sử dụng phải sau ngày sản xuất.");
        transaction(con -> dao.taoPhieuNhap(con, session.accountId(), norm(maPhieu), norm(maLo), soLo.trim(), norm(maNcc), loaiHang, norm(maHang), ngaySanXuat, hanSuDung, soLuong, donGia, clean(ghiChu)));
    }

    public void taoPhieuXuat(String maPhieu, String maLo, String boPhanNhan, String nguoiNhan, String lyDo, int soLuong) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu xuất");
        checkCode(maLo, "Mã lô");
        required(boPhanNhan, 100, "Bộ phận nhận");
        optional(nguoiNhan, 100, "Người nhận");
        optional(lyDo, 300, "Lý do");
        if (soLuong <= 0) throw new IllegalArgumentException("Số lượng xuất phải lớn hơn 0.");
        transaction(con -> dao.taoPhieuXuat(con, session.accountId(), norm(maPhieu), norm(maLo), boPhanNhan.trim(), clean(nguoiNhan), clean(lyDo), soLuong));
    }

    public void guiKiemKe(String maPhieu, String maLo, int soLuongThucTe, String lyDo) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu kiểm kê");
        checkCode(maLo, "Mã lô");
        required(lyDo, 500, "Lý do");
        if (soLuongThucTe < 0) throw new IllegalArgumentException("Số lượng thực tế không được âm.");
        transaction(con -> dao.taoYeuCauKiemKe(con, session.accountId(), norm(maPhieu), norm(maLo), soLuongThucTe, lyDo.trim()));
    }

    public void duyetKiemKe(String maPhieu) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu kiểm kê");
        transaction(con -> dao.duyetKiemKe(con, session.accountId(), norm(maPhieu)));
    }

    public void guiHuy(String id, String lot, String type, int quantity, String reason) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(id, "Mã phiếu hủy");
        checkCode(lot, "Mã lô");
        required(reason, 500, "Lý do");
        if (quantity <= 0) throw new IllegalArgumentException("Số lượng hủy phải lớn hơn 0.");
        transaction(con -> dao.taoYeuCauHuy(con, session.accountId(), norm(id), norm(lot), type, quantity, reason.trim()));
    }

    public void tuChoiKiemKe(String maPhieu, String reason) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        checkCode(maPhieu, "Mã phiếu kiểm kê");
        required(reason, 500, "Lý do từ chối");
        transaction(con -> dao.tuChoiKiemKe(con, session.accountId(), norm(maPhieu), reason.trim()));
    }
    private void transaction(SqlAction action) throws SQLException {
        try (Connection con = TeamDevConnection.open()) {
            con.setAutoCommit(false);
            try {
                action.run(con);
                con.commit();
            } catch (SQLException | RuntimeException error) {
                try {
                    con.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    public static void checkCode(String value, String label) {
        String s = norm(value);
        if (s.isEmpty() || s.length() > 10 || !s.matches("[A-Z0-9_-]+")) throw new IllegalArgumentException(label + " bắt buộc, tối đa 10 ký tự A-Z, 0-9, _ hoặc -.");
    }

    public static String norm(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    public static void required(String value, int max, String label) {
        if (value == null || value.trim().isEmpty() || value.trim().length() > max) throw new IllegalArgumentException(label + " bắt buộc và tối đa " + max + " ký tự.");
    }

    public static void optional(String value, int max, String label) {
        if (value != null && value.trim().length() > max) throw new IllegalArgumentException(label + " tối đa " + max + " ký tự.");
    }

    public static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @FunctionalInterface
    private interface SqlAction {
        void run(Connection con) throws SQLException;
    }
}
