package com.quanlynhakhoa.view.kho.hopcapcuu;

import com.quanlynhakhoa.controller.kho.hopcapcuu.HopCapCuuController;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.service.kho.hopcapcuu.HopCapCuuService;
import com.quanlynhakhoa.view.hethong.AppTheme;
import com.quanlynhakhoa.view.kho.KhoGiaoDien;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

/** Swing screen for current-kit inspections and their saved history. */
public final class HopCapCuuPanel extends JPanel {
    final JTabbedPane tabs = new JTabbedPane();
    final JTextField checkId = new JTextField(), note = new JTextField();
    final JButton refreshCatalog = new JButton("Tải danh mục"), save = new JButton("Lưu lần kiểm tra"),
            refreshHistory = new JButton("Tải lịch sử");
    final JLabel cycleStatus = new JLabel("Đang tải lịch kiểm tra...");
    final DefaultTableModel catalogModel = new DefaultTableModel(new Object[]{
            "Mã mục", "Tên mục", "ĐVT", "Tối thiểu", "Đang có", "Hạn gần nhất",
            "SL thực tế", "Hạn thực tế yyyy-MM-dd", "Ghi chú danh mục"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return column == 6 || column == 7; }
    };
    final DefaultTableModel historyModel = new DefaultTableModel(new Object[]{
            "Mã kiểm tra", "Thời gian", "Nhân viên", "Kết quả", "Ghi chú", "Số mục"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    final DefaultTableModel detailModel = new DefaultTableModel(new Object[]{
            "Mã mục", "Tên mục", "SL đã kiểm", "Định mức", "Hạn sử dụng", "Đạt"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    final JTable catalog = new JTable(catalogModel), history = new JTable(historyModel), details = new JTable(detailModel);

    public HopCapCuuPanel(DesktopSession session) {
        setLayout(new BorderLayout(0, 12));
        setBackground(AppTheme.BACKGROUND);
        setBorder(new EmptyBorder(24, 26, 20, 26));
        JPanel inspectionPage = new JPanel(new BorderLayout(8, 8));
        JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
        form.add(new JLabel("Mã lần kiểm tra (≤10)"));
        form.add(checkId);
        form.add(new JLabel("Ghi chú"));
        form.add(note);
        form.add(refreshCatalog);
        form.add(save);

        JPanel heading = new JPanel(new BorderLayout(0, 8));
        heading.setOpaque(false);
        heading.add(form, BorderLayout.CENTER);
        heading.add(cycleStatus, BorderLayout.SOUTH);
        inspectionPage.add(heading, BorderLayout.NORTH);
        inspectionPage.add(new JScrollPane(catalog), BorderLayout.CENTER);
        inspectionPage.add(new JLabel("Nhập số lượng và hạn dùng thực tế cho từng mục. Đạt khi đủ định mức và hạn dùng còn trên 30 ngày."), BorderLayout.SOUTH);

        JPanel historyPage = new JPanel(new BorderLayout(8, 8));
        historyPage.add(refreshHistory, BorderLayout.NORTH);
        JSplitPane historySplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(history), new JScrollPane(details));
        historySplit.setResizeWeight(0.58);
        historyPage.add(historySplit, BorderLayout.CENTER);
        historyPage.add(new JLabel("Chọn một lần kiểm tra để xem số lượng, hạn dùng và kết quả của từng mục."), BorderLayout.SOUTH);

        tabs.addTab("Kiểm tra danh mục", inspectionPage);
        tabs.addTab("Lịch sử kiểm tra", historyPage);
        KhoGiaoDien.styleTabs(tabs);
        add(KhoGiaoDien.header("Kiểm tra hộp cấp cứu",
                "Kiểm tra định kỳ số lượng, hạn dùng và trạng thái từng vật dụng cấp cứu."), BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        new HopCapCuuController(this, new HopCapCuuService(session));
    }

    // Controller bindings; widgets remain owned by this view.
    public DefaultTableModel catalogModel() { return catalogModel; }
    public JTextField checkId() { return checkId; }
    public DefaultTableModel detailModel() { return detailModel; }
    public JTable history() { return history; }
    public DefaultTableModel historyModel() { return historyModel; }
    public JLabel cycleStatus() { return cycleStatus; }
    public JTextField note() { return note; }
    public JButton refreshCatalog() { return refreshCatalog; }
    public JButton refreshHistory() { return refreshHistory; }
    public JButton save() { return save; }
    public JTabbedPane tabs() { return tabs; }
}
