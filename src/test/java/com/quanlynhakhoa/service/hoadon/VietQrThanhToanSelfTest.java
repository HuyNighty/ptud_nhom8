package com.quanlynhakhoa.service.hoadon;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.quanlynhakhoa.entity.ThanhToan;
import com.quanlynhakhoa.enums.PhuongThucNhapThanhToan;
import com.quanlynhakhoa.enums.PhuongThucThanhToan;
import com.quanlynhakhoa.enums.TrangThaiHoaDon;
import com.quanlynhakhoa.enums.TrangThaiThanhToan;
import com.quanlynhakhoa.model.hoadon.DongChiTietHoaDon;
import com.quanlynhakhoa.model.hoadon.DuLieuChiTietHoaDon;
import com.quanlynhakhoa.model.hoadon.PhanThanhToan;
import com.quanlynhakhoa.model.hoadon.ThongTinHoaDon;
import com.quanlynhakhoa.model.hoadon.ThongTinMaQrThanhToan;
import com.quanlynhakhoa.model.hoadon.YeuCauThanhToan;
import com.quanlynhakhoa.view.hoadon.ThanhToanForm;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import javax.swing.SwingUtilities;

/** Kiểm thử chuẩn EMVCo VietQR, quét giải mã ảnh QR thực tế và luồng cập nhật động trên ThanhToanForm. */
public final class VietQrThanhToanSelfTest {
    private static int checks;

    private static void check(boolean ok, String why) {
        checks++;
        if (!ok) throw new AssertionError(why);
    }

    private static String quetAnhQr(BufferedImage anh) throws Exception {
        int rong = anh.getWidth();
        int cao = anh.getHeight();
        byte[] doSang = new byte[rong * cao];
        for (int y = 0; y < cao; y++) {
            for (int x = 0; x < rong; x++) {
                int rgb = anh.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                doSang[y * rong + x] = (byte) ((r + 2 * g + b) / 4);
            }
        }
        LuminanceSource nguon = new LuminanceSource(rong, cao) {
            @Override public byte[] getRow(int y, byte[] row) {
                byte[] dong = (row == null || row.length < rong) ? new byte[rong] : row;
                System.arraycopy(doSang, y * rong, dong, 0, rong);
                return dong;
            }
            @Override public byte[] getMatrix() {
                return doSang;
            }
        };
        Result ketQua = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(nguon)));
        return ketQua.getText();
    }

    private static DuLieuChiTietHoaDon hoaDonMau() {
        ThongTinHoaDon hd = new ThongTinHoaDon(
                "QA26HD01", "NV01", "BN01", "Nguyễn Văn An", "PK01",
                LocalDateTime.of(2026, 12, 2, 9, 0),
                TrangThaiHoaDon.THANH_TOAN_MOT_PHAN,
                new BigDecimal("200000"),
                new BigDecimal("50000"),
                new BigDecimal("150000")
        );
        DongChiTietHoaDon dong = new DongChiTietHoaDon(1, "QA26HD01", "DV01", null, null, 1, new BigDecimal("200000"), "Cạo vôi răng");
        ThanhToan daThu = new ThanhToan("TT01", "QA26HD01", LocalDateTime.of(2026, 12, 2, 9, 10),
                new BigDecimal("50000"), PhuongThucThanhToan.TIEN_MAT, null, new BigDecimal("50000"),
                TrangThaiThanhToan.THANH_CONG, "NV01", null, null, null);
        return new DuLieuChiTietHoaDon(hd, List.of(dong), List.of(daThu));
    }

    public static void main(String[] args) throws Exception {
        TaoMaQrThanhToan boTao = new TaoMaQrThanhToan();
        check("Techcombank".equals(boTao.tenNganHang()), "Ngân hàng mặc định là Techcombank");
        check("970407".equals(boTao.maBinNganHang()), "BIN Techcombank chuẩn NAPAS 970407");
        check("19074755843010".equals(boTao.soTaiKhoan()), "Số tài khoản khớp cấu hình");
        check("Trần Phúc Khang".equals(boTao.tenChuTaiKhoan()), "Chủ tài khoản khớp cấu hình");

        ThongTinMaQrThanhToan mau = boTao.taoMaQr("QA26HD01", new BigDecimal("150000"));
        String chuoi = mau.chuoiVietQr();
        check(chuoi.startsWith("00020101021238580010A000000727012800069704070114190747558430100208QRIBFTTA"),
                "Đầu chuỗi EMVCo VietQR NAPAS 247 Techcombank chuẩn xác");
        check(chuoi.contains("530370454061500005802VN"), "Tag tiền tệ VND, số tiền 150000 và quốc gia VN đúng chuẩn");
        String phanTruocCrc = chuoi.substring(0, chuoi.length() - 4);
        String crc = chuoi.substring(chuoi.length() - 4);
        check(TaoMaQrThanhToan.tinhCrc16Ccitt(phanTruocCrc).equals(crc), "Mã kiểm tra CRC16-CCITT hợp lệ");

        BufferedImage anh = TaoMaQrThanhToan.taoAnhQr(chuoi, 136);
        check(quetAnhQr(anh).equals(chuoi), "Ảnh QR sinh ra giải mã ngược chính xác 100% chuỗi VietQR");

        // Kiểm tra tính tương thích với bộ kiểm tra nghiệp vụ ThanhToanService.validate
        ThanhToanService.validate(new YeuCauThanhToan(
                "QA26HD01",
                new BigDecimal("150000"),
                List.of(new PhanThanhToan("LANTHU01", new BigDecimal("150000"), PhuongThucThanhToan.CHUYEN_KHOAN, mau.noiDungChuyenKhoan(), null)),
                true
        ));
        checks++;

        SwingUtilities.invokeAndWait(() -> {
            try {
                ThanhToanForm form = new ThanhToanForm();
                form.showInvoice(hoaDonMau());
                form.busy(false, true, false);
                check(!form.pnlMaQr.isVisible(), "Mặc định Tiền mặt không hiển thị khung QR");
                check(form.txtSoTien.getText().isBlank(), "Mặc định Tiền mặt chưa tự điền số tiền");

                // 1. Chọn Chuyển khoản -> tự điền đúng số tiền còn nợ của hóa đơn (150.000) và tạo mã QR
                form.cmbPhuongThuc.setSelectedItem(PhuongThucNhapThanhToan.BANK);
                check(form.pnlMaQr.isVisible(), "Chọn Chuyển khoản hiển thị khung mã QR");
                check("150.000".equals(form.txtSoTien.getText()), "Tự điền đúng số tiền còn nợ 150.000 của hóa đơn");
                ThongTinMaQrThanhToan qrToanBo = form.thongTinQrHienTai();
                BufferedImage anhToanBo = form.anhQrHienTai();
                check(qrToanBo != null && anhToanBo != null, "Đã sinh mã QR ngay khi chọn Chuyển khoản");
                check(qrToanBo.soTien().compareTo(new BigDecimal("150000")) == 0, "Số tiền trong QR bằng 150.000");
                check(qrToanBo.noiDungChuyenKhoan().equals(form.txtMaGiaoDich.getText()), "Tự điền mã nội dung vào ô Tham chiếu chuyển khoản");
                check(quetAnhQr(anhToanBo).equals(qrToanBo.chuoiVietQr()), "Ảnh QR trên form quét ra đúng chuỗi 150.000");

                // 2. Thanh toán 1 phần -> nhập vào ô Số tiền thu sẽ tạo lại 1 mã QR khác
                form.txtSoTien.setText("60000");
                ThongTinMaQrThanhToan qrMotPhan = form.thongTinQrHienTai();
                BufferedImage anhMotPhan = form.anhQrHienTai();
                check(qrMotPhan != null && anhMotPhan != null, "Đã sinh lại mã QR cho số tiền thu 1 phần");
                check(qrMotPhan.soTien().compareTo(new BigDecimal("60000")) == 0, "Số tiền trong QR mới bằng 60.000");
                check(!qrMotPhan.chuoiVietQr().equals(qrToanBo.chuoiVietQr()), "Chuỗi VietQR mới khác hoàn toàn mã cũ");
                check(!qrMotPhan.noiDungChuyenKhoan().equals(qrToanBo.noiDungChuyenKhoan()), "Mã nội dung chuyển khoản mới khác mã cũ");
                check(qrMotPhan.noiDungChuyenKhoan().equals(form.txtMaGiaoDich.getText()), "Ô Tham chiếu chuyển khoản cập nhật theo mã mới");
                String quetMotPhan = quetAnhQr(anhMotPhan);
                check(quetMotPhan.equals(qrMotPhan.chuoiVietQr()) && quetMotPhan.contains("540560000"),
                        "Quét ảnh QR mới ra đúng số tiền 60.000 VND");

                // 3. Sự kiện focusLost định dạng lại 60000 -> 60.000 KHÔNG làm nhảy mất mã QR khách đang quét
                for (FocusListener listener : form.txtSoTien.getFocusListeners()) {
                    listener.focusLost(new FocusEvent(form.txtSoTien, FocusEvent.FOCUS_LOST));
                }
                check("60.000".equals(form.txtSoTien.getText()), "Định dạng hiển thị 60.000 sau khi rời ô");
                check(form.thongTinQrHienTai() == qrMotPhan && qrMotPhan.noiDungChuyenKhoan().equals(form.txtMaGiaoDich.getText()),
                        "Định dạng dấu chấm phần nghìn không làm đổi mã QR đang hiển thị");

                // 4. Bấm Thu hết còn nợ -> tạo lại mã QR mới cho 150.000
                form.btnThuHet.doClick();
                ThongTinMaQrThanhToan qrThuHet = form.thongTinQrHienTai();
                check(qrThuHet != null && qrThuHet.soTien().compareTo(new BigDecimal("150000")) == 0, "Thu hết còn nợ cập nhật QR về 150.000");
                check(!qrThuHet.chuoiVietQr().equals(qrMotPhan.chuoiVietQr()), "Mã QR khi bấm Thu hết còn nợ khác mã 1 phần");

                // 5. Nhập số tiền vượt nợ -> ẩn ảnh QR để chặn quét nhầm
                form.txtSoTien.setText("200.000");
                check(form.thongTinQrHienTai() == null && form.lblAnhQr.getIcon() == null,
                        "Nhập vượt số tiền còn nợ không cho phép hiển thị mã QR quét nhầm");

                // 6. Chuyển về Tiền mặt -> ẩn khung QR
                form.cmbPhuongThuc.setSelectedItem(PhuongThucNhapThanhToan.CASH);
                check(!form.pnlMaQr.isVisible() && form.thongTinQrHienTai() == null, "Chuyển sang Tiền mặt ẩn khung QR");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        System.out.println("PASS VietQrThanhToanSelfTest: " + checks + " checks; Techcombank EMVCo VietQR, CRC16, QR image decode and dynamic partial/full regeneration.");
        System.exit(0);
    }
}
