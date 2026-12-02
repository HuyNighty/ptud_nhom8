package com.quanlynhakhoa.view.kho.hopcapcuu;

import com.quanlynhakhoa.controller.kho.hopcapcuu.HopCapCuuController;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.service.kho.hopcapcuu.HopCapCuuService;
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
import javax.swing.table.DefaultTableModel;

public final class HopCapCuuPanel extends JPanel {
    final JTabbedPane tabs = new JTabbedPane();
    final JTextField checkId = new JTextField(), note = new JTextField();
    final JButton refreshCatalog = new JButton("Tải danh mục"), save = new JButton("Lưu lần kiểm tra"), refreshHistory = new JButton("Tải lịch sử");
    final DefaultTableModel catalogModel = new DefaultTableModel(new Object[]{"Mã mục", "Tên mục", "ĐVT", "Tối thiểu", "Đang có", "Hạn gần nhất", "SL thực tế", "Hạn thực tế yyyy-MM-dd", "Ghi chú danh mục", "Dữ liệu mẫu"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return c == 6 || c == 7;
        }
    };
    final DefaultTableModel historyModel = new DefaultTableModel(new Object[]{"Mã kiểm tra", "Thời gian", "Nhân viên", "Kết quả", "Ghi chú", "Số mục"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    final DefaultTableModel detailModel = new DefaultTableModel(new Object[]{"Mã mục", "Tên mục hiện tại", "SL đã kiểm", "Hạn sử dụng", "Kết quả đã lưu"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    final JTable catalog = new JTable(catalogModel), history = new JTable(historyModel);
    final JLabel catalogStatus = new JLabel(" "), historyStatus = new JLabel(" "), detailStatus = new JLabel("Chọn một lần kiểm tra để xem chi tiết.");

    public HopCapCuuPanel(DesktopSession session) {
        setLayout(new BorderLayout());
        JPanel page = new JPanel(new BorderLayout(8, 8));
        JPanel form = new JPanel(new GridLayout(0, 4, 7, 7));
        form.add(new JLabel("Mã lần kiểm tra (≤10)"));
        form.add(checkId);
        form.add(new JLabel("Ghi chú"));
        form.add(note);
        form.add(refreshCatalog);
        form.add(save);
        page.add(form, BorderLayout.NORTH);
        page.add(new JScrollPane(catalog), BorderLayout.CENTER);
        JPanel catalogFooter = new JPanel(new GridLayout(0, 1));
        catalogFooter.add(new JLabel("Nhập số lượng thực tế cho từng mục và hạn dùng nếu có. Dữ liệu mẫu chỉ dùng minh họa."));
        catalogFooter.add(catalogStatus);
        page.add(catalogFooter, BorderLayout.SOUTH);

        JPanel historyPage = new JPanel(new BorderLayout());
        JPanel historyActions = new JPanel(new BorderLayout(8, 0));
        historyActions.add(refreshHistory, BorderLayout.WEST);
        historyActions.add(historyStatus, BorderLayout.CENTER);
        historyPage.add(historyActions, BorderLayout.NORTH);
        history.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        history.setAutoCreateRowSorter(true);
        JTable detail = new JTable(detailModel);
        JPanel detailPage = new JPanel(new BorderLayout());
        detailPage.add(detailStatus, BorderLayout.NORTH);
        detailPage.add(new JScrollPane(detail), BorderLayout.CENTER);
        JSplitPane historySplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(history), detailPage);
        historySplit.setResizeWeight(0.5);
        historyPage.add(historySplit, BorderLayout.CENTER);

        tabs.addTab("Kiểm tra danh mục", page);
        tabs.addTab("Lịch sử kiểm tra", historyPage);
        add(tabs, BorderLayout.CENTER);
        new HopCapCuuController(this, new HopCapCuuService(session));
    }

    // Controller bindings; widgets remain owned by this view.
    public DefaultTableModel catalogModel() { return catalogModel; }
    public JTable catalog() { return catalog; }
    public JLabel catalogStatus() { return catalogStatus; }
    public JLabel historyStatus() { return historyStatus; }
    public JLabel detailStatus() { return detailStatus; }
    public JTextField checkId() { return checkId; }
    public DefaultTableModel detailModel() { return detailModel; }
    public JTable history() { return history; }
    public DefaultTableModel historyModel() { return historyModel; }
    public JTextField note() { return note; }
    public JButton refreshCatalog() { return refreshCatalog; }
    public JButton refreshHistory() { return refreshHistory; }
    public JButton save() { return save; }
    public JTabbedPane tabs() { return tabs; }
}
