package com.quanlynhakhoa.view.kho.quytrinh;

import com.quanlynhakhoa.controller.kho.quytrinh.QuyTrinhKhoController;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.view.kho.cungung.YeuCauCungUngPanel;
import com.quanlynhakhoa.service.kho.quytrinh.QuyTrinhKhoService;
import com.quanlynhakhoa.view.hethong.AppTheme;
import com.quanlynhakhoa.view.kho.KhoGiaoDien;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

/** Nhập, xuất và ghi nhận chênh lệch tồn kho; mọi ghi dữ liệu đi qua service. */
public final class QuyTrinhKhoPanel extends JPanel {
    private final JTabbedPane tabs = new JTabbedPane();
    private final ReceiptTab phieuNhap = new ReceiptTab();
    private final IssueTab phieuXuat = new IssueTab();
    private final StocktakeTab kiemKe = new StocktakeTab();
    private final ReturnTab hoanTra = new ReturnTab();

    private final YeuCauCungUngPanel cungUng;
    private final TraNhaCungCapPanel traNhaCungCap;

    public QuyTrinhKhoPanel(DesktopSession session) {
        QuyTrinhKhoService service = new QuyTrinhKhoService(session);
        cungUng = new YeuCauCungUngPanel(session, true);
        traNhaCungCap = new TraNhaCungCapPanel(service);
        setLayout(new BorderLayout(0, 12));
        setBackground(AppTheme.BACKGROUND);
        setBorder(new EmptyBorder(24, 26, 20, 26));
        tabs.addTab("Nhập kho", phieuNhap);
        tabs.addTab("Xuất kho", phieuXuat);
        tabs.addTab("Kiểm kê / hủy hàng", kiemKe);
        tabs.addTab("Hoàn trả kho", hoanTra);
        tabs.addTab("Yêu cầu cấp phát", cungUng);
        tabs.addTab("Trả nhà cung cấp", traNhaCungCap);
        KhoGiaoDien.styleTabs(tabs);
        add(KhoGiaoDien.header("Nhập / xuất kho",
                "Lập phiếu nhập, xuất, kiểm kê, hoàn trả và xử lý yêu cầu cấp phát nội bộ."), BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        new QuyTrinhKhoController(this, service);
    }

    public void openSection(String section) {
        JPanel target = switch (section) {
            case "receipt" -> phieuNhap;
            case "issue" -> phieuXuat;
            case "stocktake" -> kiemKe;
            case "internal-return" -> hoanTra;
            case "supply" -> cungUng;
            case "supplier-return" -> traNhaCungCap;
            default -> throw new IllegalArgumentException("Không tìm thấy nghiệp vụ kho.");
        };
        tabs.setSelectedComponent(target);
    }

    public JTabbedPane tabs() { return tabs; }
    public ReceiptTab receipt() { return phieuNhap; }
    public IssueTab issue() { return phieuXuat; }
    public StocktakeTab stocktake() { return kiemKe; }
    public ReturnTab returnTab() { return hoanTra; }

    public static final class ReturnTab extends JPanel {
        public final JTextField search = new JTextField(12);
        public final JTextField id = new JTextField(), quantity = new JTextField(), reason = new JTextField();
        public final JCheckBox sealed = new JCheckBox("Còn nguyên niêm phong, không hư hỏng");
        public final JButton find = new JButton("Tìm phiếu xuất"), save = new JButton("Lưu hoàn trả");
        public final JButton refreshHistory = new JButton("Tải lịch sử");
        public final JLabel status = new JLabel("Tìm phiếu xuất để bắt đầu.");
        public final JTable issues = table("Phiếu xuất gốc", "Ngày xuất", "Bộ phận nhận");
        public final JTable lots = table("Mã lô", "Số lô", "Mã hàng", "Mặt hàng", "Hạn dùng", "Đã xuất", "Đã trả", "Còn được trả");
        public final JTable history = table("Mã hoàn trả", "Phiếu xuất gốc", "Ngày trả", "Nhân viên", "Lý do");
        public final JTable details = table("Mã lô", "Số lô", "Mã hàng", "Mặt hàng", "Số lượng trả");

        ReturnTab() {
            setLayout(new BorderLayout(8, 8));
            JPanel create = new JPanel(new BorderLayout(8, 8));
            JPanel searchBar = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING));
            row(searchBar, "Mã phiếu xuất", search);
            searchBar.add(find);
            create.add(searchBar, BorderLayout.NORTH);
            create.add(split(issues, "Phiếu xuất", lots, "Các lô của phiếu xuất đã chọn"), BorderLayout.CENTER);
            JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
            row(form, "Mã hoàn trả (≤10)", id);
            row(form, "Số lượng trả", quantity);
            row(form, "Lý do trả", reason);
            form.add(sealed);
            form.add(save);
            create.add(form, BorderLayout.SOUTH);

            JPanel past = new JPanel(new BorderLayout(8, 8));
            JPanel tools = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING));
            tools.add(refreshHistory);
            past.add(tools, BorderLayout.NORTH);
            past.add(split(history, "Các lần hoàn trả gần nhất", details, "Chi tiết lần hoàn trả đã chọn"), BorderLayout.CENTER);
            JTabbedPane sections = new JTabbedPane();
            sections.addTab("Lập phiếu", create);
            sections.addTab("Lịch sử", past);
            KhoGiaoDien.styleTabs(sections);
            add(sections, BorderLayout.CENTER);
            add(status, BorderLayout.SOUTH);
        }

        private static JTable table(String... columns) {
            JTable table = new JTable(model(columns));
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setAutoCreateRowSorter(true);
            return table;
        }

        private static JSplitPane split(JTable top, String topLabel, JTable bottom, String bottomLabel) {
            JScrollPane first = new JScrollPane(top), second = new JScrollPane(bottom);
            first.setBorder(javax.swing.BorderFactory.createTitledBorder(topLabel));
            second.setBorder(javax.swing.BorderFactory.createTitledBorder(bottomLabel));
            JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, first, second);
            split.setResizeWeight(0.5);
            return split;
        }
    }

    private static void row(JPanel panel, String label, java.awt.Component field) {
        panel.add(new JLabel(label));
        panel.add(field);
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    public static final class ReceiptTab extends JPanel {
        final JTextField maPhieu = new JTextField(), maLo = new JTextField(), soLo = new JTextField(), maNcc = new JTextField();
        final JComboBox<String> loai = new JComboBox<>(new String[]{"THUOC", "VATTU"});
        final JTextField maHang = new JTextField(), ngaySX = new JTextField(), hanSD = new JTextField();
        final JTextField soLuong = new JTextField(), donGia = new JTextField(), ghiChu = new JTextField();
        final JButton btnLuu = new JButton("Tạo phiếu nhập"), btnLamMoi = new JButton("Làm mới");
        final DefaultTableModel duLieu = model("Mã phiếu", "Ngày nhập", "Nhà cung cấp", "Trạng thái", "Mã lô", "Số lượng", "Đơn giá");

        ReceiptTab() {
            setLayout(new BorderLayout(10, 10));
            JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
            row(form, "Mã phiếu (≤10)", maPhieu);
            row(form, "Mã lô mới (≤10)", maLo);
            row(form, "Số lô nhà sản xuất", soLo);
            row(form, "Mã nhà cung cấp", maNcc);
            row(form, "Loại hàng", loai);
            row(form, "Mã thuốc/vật tư", maHang);
            row(form, "Ngày sản xuất yyyy-MM-dd", com.quanlynhakhoa.view.hethong.DateInput.iso(ngaySX,"ngày sản xuất"));
            row(form, "Hạn sử dụng yyyy-MM-dd", com.quanlynhakhoa.view.hethong.DateInput.iso(hanSD,"hạn sử dụng"));
            row(form, "Số lượng", soLuong);
            row(form, "Đơn giá nhập", donGia);
            row(form, "Ghi chú", ghiChu);
            form.add(btnLuu);
            form.add(btnLamMoi);
            JPanel north = new JPanel(new BorderLayout(0, 10));
            north.setOpaque(false);
            north.add(KhoGiaoDien.sectionHeader("Nhập kho", "Ghi nhận hàng nhận vào kho theo nhà cung cấp và lô."), BorderLayout.NORTH);
            north.add(form, BorderLayout.CENTER);
            add(north, BorderLayout.NORTH);
            add(new JScrollPane(new JTable(duLieu)), BorderLayout.CENTER);
            add(new JLabel("Một phiếu nhập ghi một lô; mã thuốc/vật tư và nhà cung cấp phải tồn tại trong danh mục."), BorderLayout.SOUTH);
        }

        public JTextField maPhieu() { return maPhieu; }
        public JTextField maLo() { return maLo; }
        public JTextField soLo() { return soLo; }
        public JTextField maNcc() { return maNcc; }
        public JComboBox<String> loai() { return loai; }
        public JTextField maHang() { return maHang; }
        public JTextField ngaySX() { return ngaySX; }
        public JTextField hanSD() { return hanSD; }
        public JTextField soLuong() { return soLuong; }
        public JTextField donGia() { return donGia; }
        public JTextField ghiChu() { return ghiChu; }
        public JButton save() { return btnLuu; }
        public JButton refresh() { return btnLamMoi; }
        public DefaultTableModel data() { return duLieu; }
    }

    public static final class IssueTab extends JPanel {
        final JTextField maPhieu = new JTextField(), maLo = new JTextField(), boPhan = new JTextField();
        final JTextField nguoiNhan = new JTextField(), lyDo = new JTextField(), soLuong = new JTextField();
        final JButton btnLuu = new JButton("Tạo phiếu xuất"), btnLamMoi = new JButton("Làm mới");
        final DefaultTableModel duLieu = model("Mã phiếu", "Ngày xuất", "Bộ phận", "Người nhận", "Nhân viên", "Trạng thái", "Mã lô", "Số lượng");

        IssueTab() {
            setLayout(new BorderLayout(10, 10));
            JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
            row(form, "Mã phiếu (≤10)", maPhieu);
            row(form, "Mã lô", maLo);
            row(form, "Bộ phận nhận", boPhan);
            row(form, "Người nhận", nguoiNhan);
            row(form, "Lý do", lyDo);
            row(form, "Số lượng", soLuong);
            form.add(btnLuu);
            form.add(btnLamMoi);
            JPanel north = new JPanel(new BorderLayout(0, 10));
            north.setOpaque(false);
            north.add(KhoGiaoDien.sectionHeader("Xuất kho", "Ghi nhận cấp phát theo lô, số lượng và người nhận."), BorderLayout.NORTH);
            north.add(form, BorderLayout.CENTER);
            add(north, BorderLayout.NORTH);
            add(new JScrollPane(new JTable(duLieu)), BorderLayout.CENTER);
            add(new JLabel("Tồn lô chỉ giảm nếu đủ số lượng; mỗi phiếu xuất ghi một lô."), BorderLayout.SOUTH);
        }

        public JTextField maPhieu() { return maPhieu; }
        public JTextField maLo() { return maLo; }
        public JTextField boPhan() { return boPhan; }
        public JTextField nguoiNhan() { return nguoiNhan; }
        public JTextField lyDo() { return lyDo; }
        public JTextField soLuong() { return soLuong; }
        public JButton save() { return btnLuu; }
        public JButton refresh() { return btnLamMoi; }
        public DefaultTableModel data() { return duLieu; }
    }

    public static final class StocktakeTab extends JPanel {
        final JTextField maPhieu = new JTextField(), maLo = new JTextField(), soLuongThucTe = new JTextField(), lyDo = new JTextField();
        final JButton btnLuu = new JButton("Gửi phiếu"), btnLamMoi = new JButton("Làm mới"), btnDuyet = new JButton("Duyệt"), btnTuChoi = new JButton("Từ chối");
        final JComboBox<String> type = new JComboBox<>(new String[]{"Kiểm kê", "Hư hỏng", "Hết hạn"});
        final JLabel quantityLabel = new JLabel("Số lượng thực tế");
        final DefaultTableModel duLieu = model("Mã phiếu", "Thời gian", "Tạo bởi", "Lý do", "Trạng thái", "Mã lô", "SL hệ thống lúc lập", "SL dự kiến sau xử lý", "Loại");
        final JTable table = new JTable(duLieu);

        StocktakeTab() {
            setLayout(new BorderLayout(10, 10));
            JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
            row(form, "Mã phiếu (≤10)", maPhieu);
            row(form, "Mã lô", maLo);
            row(form, "Loại phiếu", type);
            form.add(quantityLabel);
            form.add(soLuongThucTe);
            type.addActionListener(event -> quantityLabel.setText(type.getSelectedIndex()==0 ? "Số lượng thực tế" : "Số lượng hủy"));
            row(form, "Lý do", lyDo);
            form.add(btnLuu);
            form.add(btnLamMoi);
            form.add(btnDuyet);
            form.add(btnTuChoi);
            JPanel north = new JPanel(new BorderLayout(0, 10));
            north.setOpaque(false);
            north.add(KhoGiaoDien.sectionHeader("Kiểm kê và điều chỉnh", "Gửi chênh lệch, hàng hư hỏng hoặc hết hạn để quản lý duyệt."), BorderLayout.NORTH);
            north.add(form, BorderLayout.CENTER);
            add(north, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
            add(new JLabel("Phiếu kiểm kê chờ duyệt tạm khóa lô. Người duyệt phải khác người lập."), BorderLayout.SOUTH);
        }

        public JTextField maPhieu() { return maPhieu; }
        public JTextField maLo() { return maLo; }
        public JTextField actual() { return soLuongThucTe; }
        public String adjustmentType() {
            return switch(type.getSelectedIndex()) {
                case 1 -> "HU_HONG";
                case 2 -> "HET_HAN";
                default -> "KIEM_KE";
            };
        }
        public JTextField reason() { return lyDo; }
        public JButton save() { return btnLuu; }
        public JButton refresh() { return btnLamMoi; }
        public JButton approve() { return btnDuyet; }
        public JButton reject() { return btnTuChoi; }
        public String selectedId() {
            int r = table.getSelectedRow();
            return r < 0 ? null : String.valueOf(duLieu.getValueAt(table.convertRowIndexToModel(r), 0));
        }
        public DefaultTableModel data() { return duLieu; }
    }
}
