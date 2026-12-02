package com.quanlynhakhoa.view.hoadon;

import com.quanlynhakhoa.enums.PhuongThucNhapThanhToan;
import com.quanlynhakhoa.enums.PhuongThucThanhToan;
import com.quanlynhakhoa.model.hoadon.DuLieuChiTietHoaDon;
import com.quanlynhakhoa.model.hoadon.ThongTinMaQrThanhToan;
import com.quanlynhakhoa.model.hoadon.YeuCauThanhToan;
import com.quanlynhakhoa.service.hoadon.TaoMaQrThanhToan;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.util.Objects;
import javax.swing.*;
import javax.swing.event.*;

/** Shared collection form. UI previews never replace transaction validation in PaymentService. */
public final class ThanhToanForm extends JPanel {
    private static final int KICH_THUOC_ANH_QR = 104;
    private static final int KICH_THUOC_ANH_QR_PHONG_TO = 300;

    public final JTextField txtSoTien = new JTextField(), txtTienMat = new JTextField("0"), txtChuyenKhoan = new JTextField("0"), txtKhachDua = new JTextField(), txtMaGiaoDich = new JTextField();
    public final JComboBox<PhuongThucNhapThanhToan> cmbPhuongThuc = new JComboBox<>(PhuongThucNhapThanhToan.values());
    public final JCheckBox chkDaNhanChuyenKhoan = new JCheckBox("<html>Đã kiểm tra và nhận đủ tiền chuyển khoản</html>");
    public final JButton btnThuTien = new JButton("Xác nhận thu tiền"), btnThuHet = new JButton("Thu hết còn nợ"), btnKiemTra = new JButton("Kiểm tra kết quả lần thu"), btnThuLai = new JButton("Xác nhận lại lần thu này");
    public final JLabel lblTrangThai = new JLabel("Tìm và chọn hóa đơn còn nợ để bắt đầu thu tiền.");
    public final JLabel lblPhanBo = new JLabel("Tổng phân bổ: —"), lblNoSauThu = new JLabel("Còn nợ sau thu: —"), lblTienThua = new JLabel("Tiền thừa trả khách: —");

    public final JPanel pnlMaQr = new JPanel(new BorderLayout(10, 0));
    public final JLabel lblAnhQr = new JLabel("", SwingConstants.CENTER);
    public final JLabel lblNganHangQr = new JLabel();
    public final JLabel lblSoTaiKhoanQr = new JLabel();
    public final JLabel lblChuTaiKhoanQr = new JLabel();
    public final JLabel lblSoTienQr = new JLabel();
    public final JLabel lblNoiDungQr = new JLabel();
    public final JLabel lblGhiChuQr = new JLabel();

    private final LichSuHoaDonPanel pnlLichSu = new LichSuHoaDonPanel();
    private final JPanel pnlTienMat = GiaoDienHoaDon.field("Thu bằng tiền mặt", txtTienMat), pnlChuyenKhoan = GiaoDienHoaDon.field("Thu bằng chuyển khoản", txtChuyenKhoan);
    private final JPanel pnlTienKhachDua = GiaoDienHoaDon.field("Tiền khách đưa", txtKhachDua), pnlThamChieu = GiaoDienHoaDon.field("Tham chiếu chuyển khoản", txtMaGiaoDich);
    private final JPanel pnlActions = new JPanel(new CardLayout());
    private final TaoMaQrThanhToan boTaoQr;

    private String maHoaDonHienTai;
    private BigDecimal conNo, tienChuyenKhoanTruoc = BigDecimal.ZERO;
    private ThongTinMaQrThanhToan thongTinQrHienTai, banGhiQrCuoiCung;
    private BufferedImage anhQrHienTai, anhQrCuoiCung;
    private boolean duocThuLai, busy, chuaRoKetQua, duocThuTien, synchronizing, duocThuTrongNguCanh = true;
    private Runnable closeAction, stateListener;

    public ThanhToanForm() {
        this(new TaoMaQrThanhToan());
    }

    public ThanhToanForm(TaoMaQrThanhToan boTaoQr) {
        this.boTaoQr = Objects.requireNonNull(boTaoQr, "Bộ tạo mã QR");
        setLayout(new BorderLayout(12, 8));
        add(pnlLichSu, BorderLayout.CENTER);

        JPanel pnlReceipt = new JPanel(new BorderLayout(0, 5));
        pnlReceipt.setBorder(BorderFactory.createTitledBorder("Ghi nhận khoản thu"));

        JPanel pnlInputs = new ReceiptInputs();
        pnlInputs.add(GiaoDienHoaDon.row(GiaoDienHoaDon.field("Số tiền thu (VND)", txtSoTien), GiaoDienHoaDon.field("Phương thức thu", cmbPhuongThuc)));
        pnlInputs.add(GiaoDienHoaDon.row(pnlTienKhachDua, pnlThamChieu));
        cauHinhKhungQr();
        pnlInputs.add(pnlMaQr);

        JScrollPane scrInputs = new JScrollPane(pnlInputs) {
            @Override public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                size.height = pnlInputs.getPreferredSize().height + getInsets().top + getInsets().bottom;
                return size;
            }
        };
        scrInputs.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrInputs.setMinimumSize(new Dimension(120, 70));
        pnlReceipt.add(scrInputs, BorderLayout.CENTER);

        JPanel pnlReview = new JPanel(new BorderLayout(0, 3));
        pnlReview.add(chkDaNhanChuyenKhoan, BorderLayout.NORTH);
        JPanel pnlBalances = new JPanel();
        pnlBalances.setLayout(new BoxLayout(pnlBalances, BoxLayout.Y_AXIS));
        lblTienThua.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblNoSauThu.setAlignmentX(Component.LEFT_ALIGNMENT);
        pnlBalances.add(lblTienThua);
        pnlBalances.add(lblNoSauThu);
        pnlReview.add(pnlBalances, BorderLayout.CENTER);

        JPanel pnlCollect = GiaoDienHoaDon.row(btnThuHet, GiaoDienHoaDon.primary(btnThuTien));
        pnlActions.add(pnlCollect, "collect");
        pnlActions.add(GiaoDienHoaDon.actions(btnKiemTra, GiaoDienHoaDon.primary(btnThuLai)), "verify");
        pnlReview.add(pnlActions, BorderLayout.SOUTH);
        pnlReceipt.add(pnlReview, BorderLayout.SOUTH);

        JPanel pnlRight = GiaoDienHoaDon.topAligned(pnlReceipt);
        pnlRight.setPreferredSize(new Dimension(456, 0));
        add(pnlRight, BorderLayout.EAST);
        add(lblTrangThai, BorderLayout.SOUTH);

        txtSoTien.setToolTipText("Số tiền ghi nhận để thanh toán hóa đơn");
        txtKhachDua.setToolTipText("Tiền mặt thực nhận trước khi trả tiền thừa");
        for (JTextField input : new JTextField[]{txtSoTien, txtTienMat, txtChuyenKhoan, txtKhachDua}) {
            GiaoDienHoaDon.moneyField(input);
        }

        txtSoTien.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { amountChanged(); }
            public void removeUpdate(DocumentEvent e) { amountChanged(); }
            public void changedUpdate(DocumentEvent e) { amountChanged(); }
        });
        DocumentListener partsChanged = new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { preview(); }
            public void removeUpdate(DocumentEvent e) { preview(); }
            public void changedUpdate(DocumentEvent e) { preview(); }
        };
        txtTienMat.getDocument().addDocumentListener(partsChanged);
        txtChuyenKhoan.getDocument().addDocumentListener(partsChanged);
        txtKhachDua.getDocument().addDocumentListener(partsChanged);
        txtMaGiaoDich.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { resetConfirmation(); }
            public void removeUpdate(DocumentEvent e) { resetConfirmation(); }
            public void changedUpdate(DocumentEvent e) { resetConfirmation(); }
            private void resetConfirmation() { chkDaNhanChuyenKhoan.setSelected(false); }
        });
        cmbPhuongThuc.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (!synchronizing) {
                    chkDaNhanChuyenKhoan.setSelected(false);
                    if (method() == PhuongThucNhapThanhToan.BANK && txtSoTien.getText().isBlank()
                            && conNo != null && conNo.signum() > 0 && !chuaRoKetQua) {
                        txtSoTien.setText(GiaoDienHoaDon.moneyText(conNo));
                    } else {
                        allocate();
                        capNhatMaQrTheoSoTien();
                        preview();
                    }
                    updateControls();
                }
            }
        });
        btnThuHet.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                if (conNo != null && duocThuTien) {
                    txtSoTien.setText(GiaoDienHoaDon.moneyText(conNo));
                }
            }
        });

        busy(false, false, false);
        GiaoDienHoaDon.style(this);
        dinhDangNhanQr();
        capNhatMaQrTheoSoTien();
        updateControls();
    }

    private void cauHinhKhungQr() {
        pnlMaQr.putClientProperty("billing.surface", true);
        pnlMaQr.setBorder(BorderFactory.createCompoundBorder(
                UIManager.getBorder("ScrollPane.border"),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)
        ));

        lblAnhQr.setPreferredSize(new Dimension(KICH_THUOC_ANH_QR + 2, KICH_THUOC_ANH_QR + 2));
        lblAnhQr.setMinimumSize(new Dimension(KICH_THUOC_ANH_QR + 2, KICH_THUOC_ANH_QR + 2));
        lblAnhQr.setOpaque(true);
        lblAnhQr.setBackground(Color.WHITE);
        lblAnhQr.setBorder(BorderFactory.createLineBorder(new Color(220, 228, 238), 1));
        lblAnhQr.setToolTipText("Nhấn để phóng to mã QR thanh toán");
        lblAnhQr.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                moHopThoaiPhongToQr();
            }
        });

        JPanel pnlChiTietQr = new JPanel();
        pnlChiTietQr.putClientProperty("billing.surface", true);
        pnlChiTietQr.setLayout(new BoxLayout(pnlChiTietQr, BoxLayout.Y_AXIS));
        lblNganHangQr.setText("VietQR · " + boTaoQr.tenNganHang());
        lblSoTaiKhoanQr.setText("STK: " + boTaoQr.soTaiKhoan());
        lblChuTaiKhoanQr.setText("Chủ TK: " + boTaoQr.tenChuTaiKhoan());
        for (JLabel nhan : new JLabel[]{lblNganHangQr, lblSoTaiKhoanQr, lblChuTaiKhoanQr, lblSoTienQr, lblNoiDungQr, lblGhiChuQr}) {
            nhan.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        pnlChiTietQr.add(lblNganHangQr);
        pnlChiTietQr.add(Box.createVerticalStrut(2));
        pnlChiTietQr.add(lblSoTaiKhoanQr);
        pnlChiTietQr.add(Box.createVerticalStrut(1));
        pnlChiTietQr.add(lblChuTaiKhoanQr);
        pnlChiTietQr.add(Box.createVerticalStrut(2));
        pnlChiTietQr.add(lblSoTienQr);
        pnlChiTietQr.add(Box.createVerticalStrut(1));
        pnlChiTietQr.add(lblNoiDungQr);
        pnlChiTietQr.add(Box.createVerticalStrut(2));
        pnlChiTietQr.add(lblGhiChuQr);

        pnlMaQr.add(lblAnhQr, BorderLayout.WEST);
        pnlMaQr.add(pnlChiTietQr, BorderLayout.CENTER);
    }

    private void moHopThoaiPhongToQr() {
        if (GraphicsEnvironment.isHeadless() || thongTinQrHienTai == null) return;
        BufferedImage anhLon = TaoMaQrThanhToan.taoAnhQr(thongTinQrHienTai.chuoiVietQr(), KICH_THUOC_ANH_QR_PHONG_TO);
        JPanel noiDung = new JPanel(new BorderLayout(0, 10));
        noiDung.setBackground(Color.WHITE);
        noiDung.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        JLabel nhanAnh = new JLabel(new ImageIcon(anhLon), SwingConstants.CENTER);
        nhanAnh.setBorder(BorderFactory.createLineBorder(new Color(220, 228, 238), 1));
        JLabel nhanThongTin = new JLabel(
                "<html><div style='text-align:center;'>"
                        + "<b>VietQR · " + thongTinQrHienTai.tenNganHang() + "</b><br/>"
                        + "STK: <b>" + thongTinQrHienTai.soTaiKhoan() + "</b> · Chủ TK: <b>" + thongTinQrHienTai.tenChuTaiKhoan() + "</b><br/>"
                        + "Số tiền: <b>" + GiaoDienHoaDon.vnd(thongTinQrHienTai.soTien()) + "</b><br/>"
                        + "Nội dung: <b>" + thongTinQrHienTai.noiDungChuyenKhoan() + "</b>"
                        + "</div></html>",
                SwingConstants.CENTER
        );
        noiDung.add(nhanAnh, BorderLayout.CENTER);
        noiDung.add(nhanThongTin, BorderLayout.SOUTH);
        JOptionPane.showMessageDialog(
                SwingUtilities.getWindowAncestor(this),
                noiDung,
                "Mã QR chuyển khoản hóa đơn " + (thongTinQrHienTai.maHoaDon().isEmpty() ? "" : thongTinQrHienTai.maHoaDon()),
                JOptionPane.PLAIN_MESSAGE
        );
    }

    private void dinhDangNhanQr() {
        Font coBan = lblNganHangQr.getFont();
        if (coBan != null) {
            lblNganHangQr.setFont(coBan.deriveFont(Font.BOLD, coBan.getSize2D()));
            lblSoTienQr.setFont(coBan.deriveFont(Font.BOLD, coBan.getSize2D()));
            lblGhiChuQr.setFont(coBan.deriveFont(Font.PLAIN, Math.max(11f, coBan.getSize2D() - 1f)));
        }
        lblNganHangQr.setForeground(GiaoDienHoaDon.NAVY);
        lblGhiChuQr.setForeground(new Color(90, 104, 122));
    }

    private PhuongThucNhapThanhToan method() {
        return (PhuongThucNhapThanhToan) cmbPhuongThuc.getSelectedItem();
    }

    private void amountChanged() {
        if (synchronizing) return;
        allocate();
        capNhatMaQrTheoSoTien();
        preview();
    }

    private void allocate() {
        if (synchronizing) return;
        synchronizing = true;
        try {
            String amount = txtSoTien.getText().isBlank() ? "0" : txtSoTien.getText();
            if (method() == PhuongThucNhapThanhToan.CASH) {
                txtTienMat.setText(amount);
                txtChuyenKhoan.setText("0");
            } else if (method() == PhuongThucNhapThanhToan.BANK) {
                txtTienMat.setText("0");
                txtChuyenKhoan.setText(amount);
            }
        } finally {
            synchronizing = false;
        }
    }

    private void capNhatMaQrTheoSoTien() {
        if (synchronizing) return;
        if (method() != PhuongThucNhapThanhToan.BANK) {
            pnlMaQr.setVisible(false);
            banGhiQrCuoiCung = null;
            anhQrCuoiCung = null;
            thongTinQrHienTai = null;
            anhQrHienTai = null;
            return;
        }
        pnlMaQr.setVisible(true);
        if (chuaRoKetQua) {
            banGhiQrCuoiCung = null;
            anhQrCuoiCung = null;
            xoaMaQrHienTai("Đang chờ đối soát lần thu trước; không quét lại mã QR.");
            return;
        }
        if (conNo != null && conNo.signum() <= 0) {
            banGhiQrCuoiCung = null;
            anhQrCuoiCung = null;
            xoaMaQrHienTai("Hóa đơn không còn nợ phải thu.");
            return;
        }
        String vanBanSoTien = txtSoTien.getText();
        if (vanBanSoTien == null || vanBanSoTien.isBlank()) {
            xoaMaQrHienTai(conNo == null
                    ? "Chọn hóa đơn còn nợ để tạo mã QR thanh toán."
                    : "Nhập số tiền thu để tạo mã QR chuyển khoản.");
            return;
        }
        final BigDecimal soTien;
        try {
            soTien = GiaoDienHoaDon.moneyInput(vanBanSoTien);
        } catch (IllegalArgumentException khongHopLe) {
            xoaMaQrHienTai("Nhập số tiền VND nguyên hợp lệ để tạo mã QR.");
            return;
        }
        if (soTien.signum() <= 0) {
            xoaMaQrHienTai("Số tiền thu phải lớn hơn 0 ₫ để tạo mã QR.");
            return;
        }
        if (conNo != null && soTien.compareTo(conNo) > 0) {
            xoaMaQrHienTai("Số tiền thu vượt khoản còn nợ của hóa đơn.");
            return;
        }
        String maHoaDon = maHoaDonHienTai == null ? "" : maHoaDonHienTai.trim();
        if (banGhiQrCuoiCung != null && anhQrCuoiCung != null
                && banGhiQrCuoiCung.soTien().compareTo(soTien) == 0
                && Objects.equals(banGhiQrCuoiCung.maHoaDon(), maHoaDon)) {
            if (thongTinQrHienTai != banGhiQrCuoiCung) {
                hienThiMaQr(banGhiQrCuoiCung, anhQrCuoiCung, false);
            }
            return;
        }
        try {
            ThongTinMaQrThanhToan qrMoi = boTaoQr.taoMaQr(maHoaDon, soTien);
            BufferedImage anhMoi = TaoMaQrThanhToan.taoAnhQr(qrMoi.chuoiVietQr(), KICH_THUOC_ANH_QR);
            banGhiQrCuoiCung = qrMoi;
            anhQrCuoiCung = anhMoi;
            hienThiMaQr(qrMoi, anhMoi, true);
        } catch (IllegalArgumentException khongHopLe) {
            xoaMaQrHienTai(khongHopLe.getMessage());
        }
    }

    private void hienThiMaQr(ThongTinMaQrThanhToan qr, BufferedImage anh, boolean dienThamChieu) {
        thongTinQrHienTai = qr;
        anhQrHienTai = anh;
        lblAnhQr.setIcon(new ImageIcon(anh));
        lblAnhQr.setText("");
        lblAnhQr.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        lblSoTienQr.setText("Số tiền: " + GiaoDienHoaDon.vnd(qr.soTien()));
        lblNoiDungQr.setText("Nội dung: " + qr.noiDungChuyenKhoan());
        lblGhiChuQr.setText("");
        lblGhiChuQr.setVisible(false);
        if (dienThamChieu) {
            txtMaGiaoDich.setText(qr.noiDungChuyenKhoan());
        }
    }

    private void xoaMaQrHienTai(String thongDiep) {
        thongTinQrHienTai = null;
        anhQrHienTai = null;
        lblAnhQr.setIcon(null);
        lblAnhQr.setText("QR");
        lblAnhQr.setCursor(Cursor.getDefaultCursor());
        lblSoTienQr.setText("Số tiền: —");
        lblNoiDungQr.setText("Nội dung: —");
        lblGhiChuQr.setText("<html>" + thongDiep + "</html>");
        lblGhiChuQr.setVisible(true);
    }

    public ThongTinMaQrThanhToan thongTinQrHienTai() {
        return thongTinQrHienTai;
    }

    public BufferedImage anhQrHienTai() {
        return anhQrHienTai;
    }

    private BigDecimal moneyOrZero(JTextField input) {
        return input.getText().isBlank() ? BigDecimal.ZERO : GiaoDienHoaDon.moneyInput(input.getText());
    }

    public BigDecimal cashAmount() {
        return method() == PhuongThucNhapThanhToan.BANK ? BigDecimal.ZERO : GiaoDienHoaDon.moneyInput(txtTienMat.getText());
    }

    public BigDecimal bankAmount() {
        return method() == PhuongThucNhapThanhToan.CASH ? BigDecimal.ZERO : GiaoDienHoaDon.moneyInput(txtChuyenKhoan.getText());
    }

    private void preview() {
        if (synchronizing) return;
        try {
            BigDecimal bank = method() == PhuongThucNhapThanhToan.CASH ? BigDecimal.ZERO : moneyOrZero(txtChuyenKhoan);
            if (tienChuyenKhoanTruoc == null || tienChuyenKhoanTruoc.compareTo(bank) != 0) {
                chkDaNhanChuyenKhoan.setSelected(false);
            }
            tienChuyenKhoanTruoc = bank;
            chkDaNhanChuyenKhoan.setVisible(method() != PhuongThucNhapThanhToan.CASH && bank.signum() > 0);
            if (conNo == null) {
                lblPhanBo.setText("Tổng phân bổ: —");
                lblNoSauThu.setText("Còn nợ sau thu: —");
                lblTienThua.setText("Tiền thừa trả khách: —");
                return;
            }
            BigDecimal amount = moneyOrZero(txtSoTien), cash = method() == PhuongThucNhapThanhToan.BANK ? BigDecimal.ZERO : moneyOrZero(txtTienMat);
            BigDecimal allocated = cash.add(bank);
            lblPhanBo.setText("Tổng phân bổ: " + GiaoDienHoaDon.vnd(allocated) + (allocated.compareTo(amount) == 0 ? " · Khớp" : " · Chưa khớp"));
            lblNoSauThu.setText(amount.compareTo(conNo) > 0 ? "Số tiền thu vượt khoản còn nợ." : "Còn nợ sau thu: " + GiaoDienHoaDon.vnd(conNo.subtract(amount)));
            BigDecimal tender = cash.signum() > 0 ? moneyOrZero(txtKhachDua) : BigDecimal.ZERO;
            lblTienThua.setText(cash.signum() == 0 ? "Tiền thừa trả khách: —" : tender.compareTo(cash) < 0 ? "Tiền khách đưa chưa đủ phần tiền mặt." : "Tiền thừa trả khách: " + GiaoDienHoaDon.vnd(tender.subtract(cash)));
        } catch (IllegalArgumentException failure) {
            tienChuyenKhoanTruoc = null;
            chkDaNhanChuyenKhoan.setSelected(false);
            lblPhanBo.setText("Nhập số tiền VND nguyên hợp lệ.");
            lblNoSauThu.setText("Còn nợ sau thu: —");
            lblTienThua.setText("Tiền thừa trả khách: —");
        } finally {
            revalidate();
            repaint();
        }
    }

    private void updateControls() {
        boolean enabled = !busy && !chuaRoKetQua && duocThuTien && duocThuTrongNguCanh;
        for (Component control : new Component[]{txtSoTien, cmbPhuongThuc, txtTienMat, txtChuyenKhoan, txtKhachDua, txtMaGiaoDich, chkDaNhanChuyenKhoan, btnThuHet}) {
            control.setEnabled(enabled);
        }
        boolean cash = method() != PhuongThucNhapThanhToan.BANK, bank = method() != PhuongThucNhapThanhToan.CASH;
        pnlTienMat.setVisible(cash);
        pnlTienKhachDua.setVisible(cash);
        pnlChuyenKhoan.setVisible(bank);
        pnlThamChieu.setVisible(bank);
        pnlMaQr.setVisible(bank);
        lblTienThua.setVisible(cash);
        txtTienMat.setEditable(false);
        txtChuyenKhoan.setEditable(false);
        btnThuTien.setEnabled(enabled);
        btnKiemTra.setEnabled(!busy && chuaRoKetQua);
        btnThuLai.setVisible(duocThuLai);
        btnThuLai.setEnabled(!busy && chuaRoKetQua && duocThuLai);
        ((CardLayout) pnlActions.getLayout()).show(pnlActions, chuaRoKetQua ? "verify" : "collect");
        if (!bank) chkDaNhanChuyenKhoan.setVisible(false);
        revalidate();
        repaint();
    }

    public void restoreRequest(YeuCauThanhToan request) {
        var part = request.parts().getFirst();
        boolean bank = part.method() == PhuongThucThanhToan.CHUYEN_KHOAN;
        synchronizing = true;
        try {
            cmbPhuongThuc.setSelectedItem(bank ? PhuongThucNhapThanhToan.BANK : PhuongThucNhapThanhToan.CASH);
            txtSoTien.setText(GiaoDienHoaDon.moneyText(request.amount()));
            txtTienMat.setText(bank ? "0" : GiaoDienHoaDon.moneyText(part.amount()));
            txtChuyenKhoan.setText(bank ? GiaoDienHoaDon.moneyText(part.amount()) : "0");
            txtKhachDua.setText(part.customerTender() == null ? "" : GiaoDienHoaDon.moneyText(part.customerTender()));
            txtMaGiaoDich.setText(part.reference() == null ? "" : part.reference());
            tienChuyenKhoanTruoc = bank ? part.amount() : BigDecimal.ZERO;
            chkDaNhanChuyenKhoan.setSelected(request.transferConfirmed());
            if (bank) {
                xoaMaQrHienTai("Đang chờ đối soát lần thu " + part.id() + "; không quét lại mã QR.");
            }
        } finally {
            synchronizing = false;
        }
        updateControls();
        preview();
    }

    public void allowRetry(boolean allowed) {
        duocThuLai = allowed;
        updateControls();
    }

    public void showInvoice(DuLieuChiTietHoaDon detail) {
        pnlLichSu.showInvoice(detail);
        maHoaDonHienTai = detail.hoaDon().maHoaDon();
        conNo = detail.hoaDon().conNo();
        if (!synchronizing && !chuaRoKetQua && method() == PhuongThucNhapThanhToan.BANK
                && txtSoTien.getText().isBlank() && conNo != null && conNo.signum() > 0) {
            txtSoTien.setText(GiaoDienHoaDon.moneyText(conNo));
        } else {
            capNhatMaQrTheoSoTien();
            preview();
        }
    }

    public void loading() {
        maHoaDonHienTai = null;
        conNo = null;
        banGhiQrCuoiCung = null;
        anhQrCuoiCung = null;
        pnlLichSu.clear();
        capNhatMaQrTheoSoTien();
        preview();
        lblTrangThai.setText("Đang kiểm tra hóa đơn và lịch sử thanh toán…");
    }

    public void onClose(Runnable callback) { closeAction = callback; }
    public void onStateChange(Runnable callback) { stateListener = callback; }

    public boolean finish() {
        if (closeAction == null) return false;
        closeAction.run();
        return true;
    }

    public void closeView() {
        if (closeAction != null) {
            closeAction.run();
        } else {
            maHoaDonHienTai = null;
            conNo = null;
            pnlLichSu.clear();
            clearAmounts();
            busy(false, false, true);
            lblTrangThai.setText("Phiên đã đăng xuất.");
        }
    }

    public boolean isWorking() { return busy; }
    public boolean hasUncertainResult() { return chuaRoKetQua; }
    public boolean collectionContextAllowed() { return duocThuTrongNguCanh; }

    public void setCollectionContextAllowed(boolean allowed) {
        duocThuTrongNguCanh = allowed;
        updateControls();
    }

    public void clearAmounts() {
        synchronizing = true;
        try {
            banGhiQrCuoiCung = null;
            anhQrCuoiCung = null;
            txtSoTien.setText("");
            txtTienMat.setText("0");
            txtChuyenKhoan.setText("0");
            txtKhachDua.setText("");
            txtMaGiaoDich.setText("");
            chkDaNhanChuyenKhoan.setSelected(false);
            xoaMaQrHienTai("Chọn hóa đơn còn nợ để tạo mã QR thanh toán.");
        } finally {
            synchronizing = false;
        }
        preview();
    }

    public void busy(boolean working, boolean allowed, boolean uncertainResult) {
        boolean truocDoChuaRo = chuaRoKetQua;
        busy = working;
        duocThuTien = allowed;
        chuaRoKetQua = uncertainResult;
        if (truocDoChuaRo != uncertainResult) {
            capNhatMaQrTheoSoTien();
        }
        updateControls();
        if (stateListener != null) stateListener.run();
    }

    /** Xếp dọc theo chiều cao tự nhiên của từng hàng để khung QR không làm giãn các ô nhập liệu. */
    private static final class ReceiptInputs extends JPanel implements Scrollable {
        private static final int KHOANG_CACH_DONG = 4;

        ReceiptInputs() {
            super(new LayoutManager() {
                public void addLayoutComponent(String name, Component comp) { }
                public void removeLayoutComponent(Component comp) { }

                public Dimension preferredLayoutSize(Container parent) {
                    Insets le = parent.getInsets();
                    int rong = 0;
                    int cao = le.top + le.bottom;
                    int demHienThi = 0;
                    for (Component con : parent.getComponents()) {
                        if (!con.isVisible()) continue;
                        Dimension d = con.getPreferredSize();
                        rong = Math.max(rong, d.width);
                        if (demHienThi++ > 0) cao += KHOANG_CACH_DONG;
                        cao += d.height;
                    }
                    return new Dimension(rong + le.left + le.right, cao);
                }

                public Dimension minimumLayoutSize(Container parent) {
                    return preferredLayoutSize(parent);
                }

                public void layoutContainer(Container parent) {
                    Insets le = parent.getInsets();
                    int x = le.left;
                    int y = le.top;
                    int rong = Math.max(0, parent.getWidth() - le.left - le.right);
                    for (Component con : parent.getComponents()) {
                        if (!con.isVisible()) continue;
                        int cao = con.getPreferredSize().height;
                        con.setBounds(x, y, rong, cao);
                        y += cao + KHOANG_CACH_DONG;
                    }
                }
            });
        }

        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 32; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(32, visible.height - 32); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return false; }
    }
}
