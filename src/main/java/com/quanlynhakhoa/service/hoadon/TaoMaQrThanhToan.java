package com.quanlynhakhoa.service.hoadon;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.quanlynhakhoa.model.hoadon.ThongTinMaQrThanhToan;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Sinh chuỗi EMVCo chuẩn NAPAS 247 (VietQR - QRIBFTTA) và ảnh QR offline không cần kết nối mạng.
 */
public final class TaoMaQrThanhToan {
    public static final String TEN_NGAN_HANG_MAC_DINH = "Techcombank";
    public static final String MA_BIN_TECHCOMBANK = "970407";
    public static final String SO_TAI_KHOAN_MAC_DINH = "19074755843010";
    public static final String CHU_TAI_KHOAN_MAC_DINH = "Trần Phúc Khang";

    private static final String NAPAS_GUID = "A000000727";
    private static final String DICH_VU_CHUYEN_KHOAN_NHANH = "QRIBFTTA";
    private static final String MA_TIEN_TE_VND = "704";
    private static final String MA_QUOC_GIA_VN = "VN";
    private static final String BANG_MA_THAM_CHIEU = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom NGAU_NHIEN = new SecureRandom();

    private final String tenNganHang;
    private final String maBinNganHang;
    private final String soTaiKhoan;
    private final String tenChuTaiKhoan;

    public TaoMaQrThanhToan() {
        this(TEN_NGAN_HANG_MAC_DINH, MA_BIN_TECHCOMBANK, SO_TAI_KHOAN_MAC_DINH, CHU_TAI_KHOAN_MAC_DINH);
    }

    public TaoMaQrThanhToan(String tenNganHang, String maBinNganHang, String soTaiKhoan, String tenChuTaiKhoan) {
        this.tenNganHang = Objects.requireNonNull(tenNganHang, "Tên ngân hàng").trim();
        this.maBinNganHang = kiemTraMaBin(maBinNganHang);
        this.soTaiKhoan = kiemTraSoTaiKhoan(soTaiKhoan);
        this.tenChuTaiKhoan = Objects.requireNonNull(tenChuTaiKhoan, "Tên chủ tài khoản").trim();
        if (this.tenNganHang.isEmpty() || this.tenChuTaiKhoan.isEmpty()) {
            throw new IllegalArgumentException("Thông tin tài khoản nhận QR không được để trống.");
        }
    }

    public String tenNganHang() { return tenNganHang; }
    public String maBinNganHang() { return maBinNganHang; }
    public String soTaiKhoan() { return soTaiKhoan; }
    public String tenChuTaiKhoan() { return tenChuTaiKhoan; }

    /** Tạo thông tin VietQR mới (kèm mã tham chiếu chuyển khoản mới) cho hóa đơn và số tiền thu. */
    public ThongTinMaQrThanhToan taoMaQr(String maHoaDon, BigDecimal soTien) {
        String noiDung = taoNoiDungChuyenKhoan(maHoaDon);
        return taoMaQrVoiNoiDung(maHoaDon, soTien, noiDung);
    }

    /** Tạo thông tin VietQR với nội dung chuyển khoản chỉ định sẵn (ASCII không khoảng trắng, tối đa 25 ký tự). */
    public ThongTinMaQrThanhToan taoMaQrVoiNoiDung(String maHoaDon, BigDecimal soTien, String noiDungChuyenKhoan) {
        BigDecimal tienNguyen = kiemTraSoTienVnd(soTien);
        String noiDungHopLe = kiemTraNoiDung(noiDungChuyenKhoan);
        String chuoiVietQr = taoChuoiVietQr(maBinNganHang, soTaiKhoan, tienNguyen, noiDungHopLe);
        return new ThongTinMaQrThanhToan(
                tenNganHang,
                maBinNganHang,
                soTaiKhoan,
                tenChuTaiKhoan,
                maHoaDon == null ? "" : maHoaDon.trim(),
                tienNguyen,
                noiDungHopLe,
                chuoiVietQr
        );
    }

    /** Sinh mã tham chiếu chuyển khoản ASCII chữ-số không khoảng trắng, tương thích ThanhToanService và NAPAS 247. */
    public static String taoNoiDungChuyenKhoan(String maHoaDon) {
        StringBuilder maSach = new StringBuilder();
        if (maHoaDon != null) {
            String inHoa = maHoaDon.trim().toUpperCase(Locale.ROOT);
            for (int i = 0; i < inHoa.length() && maSach.length() < 10; i++) {
                char ch = inHoa.charAt(i);
                if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) {
                    maSach.append(ch);
                }
            }
        }
        if (maSach.isEmpty()) {
            maSach.append("HD");
        }
        StringBuilder duoiNgauNhien = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            duoiNgauNhien.append(BANG_MA_THAM_CHIEU.charAt(NGAU_NHIEN.nextInt(BANG_MA_THAM_CHIEU.length())));
        }
        return "TT" + maSach + duoiNgauNhien;
    }

    /** Đóng gói chuỗi TLV theo chuẩn EMVCo MPM / VietQR NAPAS 247 kèm mã kiểm tra CRC16-CCITT. */
    public static String taoChuoiVietQr(String maBin, String soTaiKhoan, BigDecimal soTien, String noiDung) {
        String binHopLe = kiemTraMaBin(maBin);
        String tkHopLe = kiemTraSoTaiKhoan(soTaiKhoan);
        BigDecimal tienHopLe = kiemTraSoTienVnd(soTien);
        String noiDungHopLe = kiemTraNoiDung(noiDung);

        String dinhDanhThuHuong = tlv("00", binHopLe) + tlv("01", tkHopLe);
        String thongTinNapas = tlv("00", NAPAS_GUID)
                + tlv("01", dinhDanhThuHuong)
                + tlv("02", DICH_VU_CHUYEN_KHOAN_NHANH);
        String duLieuBoSung = tlv("08", noiDungHopLe);

        String phanThan = tlv("00", "01")
                + tlv("01", "12")
                + tlv("38", thongTinNapas)
                + tlv("53", MA_TIEN_TE_VND)
                + tlv("54", tienHopLe.toPlainString())
                + tlv("58", MA_QUOC_GIA_VN)
                + tlv("62", duLieuBoSung)
                + "6304";

        return phanThan + tinhCrc16Ccitt(phanThan);
    }

    /** Vẽ ảnh BufferedImage đen-trắng sắc nét từ chuỗi VietQR. */
    public static BufferedImage taoAnhQr(String chuoiVietQr, int kichThuocPx) {
        if (chuoiVietQr == null || chuoiVietQr.isBlank()) {
            throw new IllegalArgumentException("Chuỗi VietQR không được rỗng.");
        }
        if (kichThuocPx < 80 || kichThuocPx > 1024) {
            throw new IllegalArgumentException("Kích thước ảnh QR phải trong khoảng 80–1024 px.");
        }
        Map<EncodeHintType, Object> goiY = new EnumMap<>(EncodeHintType.class);
        goiY.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        goiY.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        goiY.put(EncodeHintType.MARGIN, 1);
        try {
            BitMatrix maTran = new QRCodeWriter().encode(chuoiVietQr, BarcodeFormat.QR_CODE, kichThuocPx, kichThuocPx, goiY);
            int rong = maTran.getWidth();
            int cao = maTran.getHeight();
            BufferedImage anh = new BufferedImage(rong, cao, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < cao; y++) {
                for (int x = 0; x < rong; x++) {
                    anh.setRGB(x, y, maTran.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
            return anh;
        } catch (WriterException lỗi) {
            throw new IllegalStateException("Không thể tạo hình mã QR thanh toán.", lỗi);
        }
    }

    /** Tính CRC-16/CCITT-FALSE (đa thức 0x1021, khởi tạo 0xFFFF) theo chuẩn EMVCo Tag 63. */
    public static String tinhCrc16Ccitt(String duLieuAscii) {
        byte[] bytes = duLieuAscii.getBytes(StandardCharsets.US_ASCII);
        int crc = 0xFFFF;
        for (byte b : bytes) {
            crc ^= (b & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                if ((crc & 0x8000) != 0) {
                    crc = ((crc << 1) ^ 0x1021) & 0xFFFF;
                } else {
                    crc = (crc << 1) & 0xFFFF;
                }
            }
        }
        return String.format(Locale.ROOT, "%04X", crc);
    }

    private static String tlv(String tag, String giaTri) {
        byte[] bytes = giaTri.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > 99) {
            throw new IllegalArgumentException("Độ dài trường EMVCo vượt quá 99 ký tự cho tag " + tag);
        }
        return tag + String.format(Locale.ROOT, "%02d", bytes.length) + giaTri;
    }

    private static String kiemTraMaBin(String maBin) {
        if (maBin == null || !maBin.matches("\\d{6}")) {
            throw new IllegalArgumentException("Mã BIN ngân hàng phải gồm đúng 6 chữ số.");
        }
        return maBin;
    }

    private static String kiemTraSoTaiKhoan(String soTaiKhoan) {
        if (soTaiKhoan == null) {
            throw new IllegalArgumentException("Số tài khoản không được rỗng.");
        }
        String catGon = soTaiKhoan.trim();
        if (catGon.isEmpty() || catGon.length() > 19 || !catGon.matches("[A-Za-z0-9]+")) {
            throw new IllegalArgumentException("Số tài khoản phải gồm 1–19 ký tự chữ hoặc số.");
        }
        return catGon;
    }

    private static BigDecimal kiemTraSoTienVnd(BigDecimal soTien) {
        if (soTien == null || soTien.signum() <= 0 || soTien.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Số tiền tạo QR phải là VND nguyên lớn hơn 0.");
        }
        BigDecimal tienNguyen = soTien.stripTrailingZeros();
        if (tienNguyen.scale() < 0) {
            tienNguyen = tienNguyen.setScale(0);
        }
        if (tienNguyen.toPlainString().length() > 13) {
            throw new IllegalArgumentException("Số tiền vượt giới hạn 13 chữ số của chuẩn EMVCo VietQR.");
        }
        return tienNguyen;
    }

    private static String kiemTraNoiDung(String noiDung) {
        if (noiDung == null || noiDung.isBlank() || noiDung.length() > 25 || !noiDung.equals(noiDung.trim())) {
            throw new IllegalArgumentException("Nội dung chuyển khoản VietQR cần 1–25 ký tự.");
        }
        for (int i = 0; i < noiDung.length(); i++) {
            char ch = noiDung.charAt(i);
            if (ch < 33 || ch > 126) {
                throw new IllegalArgumentException("Nội dung chuyển khoản chỉ dùng ký tự ASCII không khoảng trắng.");
            }
        }
        return noiDung;
    }
}
