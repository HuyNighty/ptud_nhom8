package com.quanlynhakhoa.view.kho.quytrinh;

import com.quanlynhakhoa.service.kho.quytrinh.QuyTrinhKhoService;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class TraNhaCungCapPanel extends JPanel {
    private record Supplier(String id, String name) {
        @Override public String toString() { return id + " — " + name; }
    }

    private final JComboBox<Supplier> suppliers = new JComboBox<>();
    private final JButton loadSuppliers = new JButton("Tải nhà cung cấp");
    private final JButton loadLots = new JButton("Tải lô đã nhập");
    private final JButton save = new JButton("Lưu phiếu trả");
    private final JButton history = new JButton("Tải lịch sử");
    private final JTextField id = new JTextField(10);
    private final JTextField quantity = new JTextField(5);
    private final JTextField reason = new JTextField(24);
    private final JLabel status = new JLabel("Tải và chọn nhà cung cấp để bắt đầu.");
    private final JTable lots = table("Phiếu nhập", "Mã lô", "Số lô", "Mã hàng", "Tồn vật lý", "Đã nhập", "Đã trả");
    private final JTable records = table("Phiếu trả", "Ngày trả", "Nhà cung cấp", "Phiếu nhập gốc", "Mã lô", "Số lượng", "Lý do");
    private String loadedFor;

    TraNhaCungCapPanel(QuyTrinhKhoService service) {
        super(new BorderLayout(8, 8));
        JPanel filters = new JPanel();
        filters.add(loadSuppliers);
        filters.add(suppliers);
        filters.add(loadLots);
        JPanel form = new JPanel(new GridLayout(0, 4, 8, 4));
        form.add(new JLabel("Mã phiếu trả")); form.add(id);
        form.add(new JLabel("Số lượng")); form.add(quantity);
        form.add(new JLabel("Lý do trả")); form.add(reason);
        form.add(save);
        JPanel create = new JPanel(new BorderLayout(8, 8));
        create.add(filters, BorderLayout.NORTH);
        create.add(new JScrollPane(lots), BorderLayout.CENTER);
        create.add(form, BorderLayout.SOUTH);
        JPanel past = new JPanel(new BorderLayout(8, 8));
        JPanel tools = new JPanel();
        tools.add(history);
        past.add(tools, BorderLayout.NORTH);
        past.add(new JScrollPane(records), BorderLayout.CENTER);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Lập phiếu", create);
        tabs.addTab("Lịch sử và chi tiết", past);
        add(tabs, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        suppliers.addActionListener(event -> clearLots());
        loadSuppliers.addActionListener(event -> run(service::nhaCungCapTraHang, rows -> {
            suppliers.removeAllItems();
            for (Object[] row : rows) suppliers.addItem(new Supplier(row[0].toString(), row[1].toString()));
            status.setText(rows.isEmpty() ? "Chưa có nhà cung cấp." : "Chọn nhà cung cấp và tải các lô đã nhập.");
        }));
        loadLots.addActionListener(event -> loadLots(service));
        history.addActionListener(event -> run(service::lichSuTraNhaCungCap, rows -> {
            fill(records, rows);
            status.setText(rows.isEmpty() ? "Chưa có phiếu trả." : "Mỗi dòng hiển thị chi tiết của một phiếu trả.");
        }));
        save.addActionListener(event -> save(service));
    }

    private void clearLots() {
        loadedFor = null;
        fill(lots, List.of());
    }

    private void loadLots(QuyTrinhKhoService service) {
        Supplier supplier = (Supplier) suppliers.getSelectedItem();
        if (supplier == null) {
            status.setText("Vui lòng chọn nhà cung cấp.");
            return;
        }
        clearLots();
        run(() -> service.loNhapTuNhaCungCap(supplier.id()), rows -> {
            fill(lots, rows);
            loadedFor = supplier.id();
            status.setText(rows.isEmpty() ? "Không tìm thấy lô thuộc phiếu nhập của nhà cung cấp." : "Chọn lô cần trả.");
        });
    }

    private void save(QuyTrinhKhoService service) {
        int selected = lots.getSelectedRow();
        Supplier supplier = (Supplier) suppliers.getSelectedItem();
        if (supplier == null || !supplier.id().equals(loadedFor) || selected < 0) {
            status.setText("Vui lòng chọn lô trong danh sách của nhà cung cấp.");
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(quantity.getText().trim());
        } catch (NumberFormatException ex) {
            status.setText("Số lượng trả phải là số nguyên dương.");
            return;
        }
        int row = lots.convertRowIndexToModel(selected);
        String receipt = lots.getModel().getValueAt(row, 0).toString();
        String lot = lots.getModel().getValueAt(row, 1).toString();
        String code = id.getText(), note = reason.getText();
        run(() -> {
            service.traNhaCungCap(code, supplier.id(), receipt, lot, amount, note);
            return null;
        }, ignored -> {
            clearLots();
            fill(records, List.of());
            id.setText("");
            quantity.setText("");
            reason.setText("");
            status.setText("Đã lưu phiếu trả. Tải lại lô hoặc lịch sử để xem kết quả.");
        });
    }

    private <T> void run(Callable<T> action, Consumer<T> success) {
        setEnabledInputs(false);
        status.setText("Đang xử lý…");
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }

            @Override protected void done() {
                try {
                    success.accept(get());
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    status.setText(cause instanceof IllegalArgumentException ? cause.getMessage()
                            : "Không thể xử lý phiếu trả. Vui lòng kiểm tra quyền hoặc cấu hình kho.");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status.setText("Đã gián đoạn xử lý.");
                } finally {
                    setEnabledInputs(true);
                }
            }
        }.execute();
    }

    private void setEnabledInputs(boolean enabled) {
        for (JComponent input : new JComponent[]{suppliers, loadSuppliers, loadLots, save, history, id, quantity, reason})
            input.setEnabled(enabled);
    }

    private static JTable table(String... columns) {
        JTable table = new JTable(new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        });
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        return table;
    }

    private static void fill(JTable table, List<Object[]> rows) {
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        rows.forEach(model::addRow);
    }
}
