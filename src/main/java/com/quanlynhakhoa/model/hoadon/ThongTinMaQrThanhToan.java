package com.quanlynhakhoa.model.hoadon;

import java.math.BigDecimal;
import java.util.Objects;

/** Thông tin một mã VietQR chuyển khoản động gắn với số tiền thu của hóa đơn. */
public record ThongTinMaQrThanhToan(
        String tenNganHang,
        String maBinNganHang,
        String soTaiKhoan,
        String tenChuTaiKhoan,
        String maHoaDon,
        BigDecimal soTien,
        String noiDungChuyenKhoan,
        String chuoiVietQr
) {
    public ThongTinMaQrThanhToan {
        Objects.requireNonNull(tenNganHang, "Tên ngân hàng");
        Objects.requireNonNull(maBinNganHang, "Mã BIN ngân hàng");
        Objects.requireNonNull(soTaiKhoan, "Số tài khoản");
        Objects.requireNonNull(tenChuTaiKhoan, "Tên chủ tài khoản");
        Objects.requireNonNull(soTien, "Số tiền");
        Objects.requireNonNull(noiDungChuyenKhoan, "Nội dung chuyển khoản");
        Objects.requireNonNull(chuoiVietQr, "Chuỗi VietQR");
    }
}
