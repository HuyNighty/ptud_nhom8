package com.quanlynhakhoa.controller.kho.quytrinh;

import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.service.kho.quytrinh.QuyTrinhKhoService;
import com.quanlynhakhoa.view.kho.quytrinh.QuyTrinhKhoPanel.ReturnTab;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

final class HoanTraKhoController {
    private final ReturnTab view;
    private final QuyTrinhKhoService service;
    private boolean initialized;
    private boolean busy;

    HoanTraKhoController(ReturnTab view, QuyTrinhKhoService service) {
        this.view = view;
        this.service = service;
        view.find.addActionListener(event -> findIssues());
        view.search.addActionListener(event -> findIssues());
        view.save.addActionListener(event -> save());
        view.refreshHistory.addActionListener(event -> loadHistory());
        view.issues.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                view.sealed.setSelected(false);
                view.quantity.setText("");
                loadLots("");
            }
        });
        view.lots.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) {
                view.sealed.setSelected(false);
                view.quantity.setText("");
                updateSave();
            }
        });
        view.history.getSelectionModel().addListSelectionListener(event -> {
            if (!busy && !event.getValueIsAdjusting()) loadDetails();
        });
        updateSave();
    }

    void loadInitial() {
        if (!initialized) findIssues();
    }

    private void findIssues() {
        if (busy) return;
        String key = view.search.getText();
        run("Đang tìm phiếu xuất…", () -> service.timPhieuXuatGoc(key), rows -> {
            initialized = true;
            fill(view.issues, rows);
            fill(view.lots, List.of());
            view.quantity.setText("");
            view.sealed.setSelected(false);
            view.status.setText(rows.isEmpty() ? "Không tìm thấy phiếu xuất đã hoàn tất." : "Chọn phiếu xuất để xem các lô.");
        });
    }

    private void loadLots(String prefix) {
        String issue = selectedId(view.issues);
        fill(view.lots, List.of());
        updateSave();
        if (issue == null) return;
        run("Đang tải lô của phiếu xuất…", () -> service.loCoTheHoanTra(issue), rows -> {
            fill(view.lots, rows);
            view.status.setText(prefix + (rows.isEmpty() ? "Phiếu xuất không có dòng chi tiết." : "Chọn lô cần hoàn trả."));
        }, prefix);
    }

    private void loadHistory() {
        run("Đang tải lịch sử hoàn trả…", service::danhSachHoanTra, rows -> {
            fill(view.history, rows);
            fill(view.details, List.of());
            view.status.setText(rows.isEmpty() ? "Chưa có phiếu hoàn trả." : "Chọn phiếu hoàn trả để xem chi tiết.");
        });
    }

    private void loadDetails() {
        String receipt = selectedId(view.history);
        fill(view.details, List.of());
        if (receipt == null) return;
        run("Đang tải chi tiết…", () -> service.chiTietHoanTra(receipt), rows -> {
            fill(view.details, rows);
            view.status.setText(rows.isEmpty() ? "Phiếu không có dòng chi tiết." : "Đang xem phiếu " + receipt + ".");
        });
    }

    private void save() {
        if (busy || !view.save.isEnabled()) return;
        final int quantity;
        try {
            quantity = Integer.parseInt(view.quantity.getText().trim());
        } catch (NumberFormatException invalid) {
            view.status.setText("Nhập số lượng trả là số nguyên dương.");
            return;
        }
        int selected = view.lots.convertRowIndexToModel(view.lots.getSelectedRow());
        long remaining = ((Number) view.lots.getModel().getValueAt(selected, 7)).longValue();
        if (quantity <= 0 || quantity > remaining) {
            view.status.setText("Số lượng trả phải lớn hơn 0 và không vượt quá " + remaining + ".");
            return;
        }
        String receipt = view.id.getText(), issue = selectedId(view.issues), lot = selectedId(view.lots);
        String reason = view.reason.getText();
        boolean sealed = view.sealed.isSelected();
        run("Đang lưu phiếu hoàn trả…", () -> {
            service.hoanTra(receipt, issue, lot, quantity, reason, sealed);
            return null;
        }, ignored -> {
            view.id.setText("");
            view.quantity.setText("");
            view.reason.setText("");
            view.sealed.setSelected(false);
            fill(view.history, List.of());
            fill(view.details, List.of());
            fill(view.lots, List.of());
            view.status.setText("Đã lưu phiếu hoàn trả. Dùng nút Tải lịch sử để xem lại.");
            SwingUtilities.invokeLater(() -> {
                if (!busy && issue.equals(selectedId(view.issues))) loadLots("Đã lưu phiếu hoàn trả. ");
            });
        });
    }

    private <T> void run(String working, Callable<T> work, Consumer<T> success) {
        run(working, work, success, "");
    }

    private <T> void run(String working, Callable<T> work, Consumer<T> success, String statusPrefix) {
        if (busy) return;
        setBusy(true);
        view.status.setText(statusPrefix + working);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }

            @Override protected void done() {
                try {
                    success.accept(get());
                } catch (ExecutionException failure) {
                    view.status.setText(statusPrefix + message(failure.getCause()));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    view.status.setText(statusPrefix + "Thao tác bị gián đoạn. Hãy tải lại dữ liệu.");
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
    }

    private void setBusy(boolean value) {
        busy = value;
        for (var widget : List.of(view.find, view.search, view.issues, view.lots, view.refreshHistory, view.history,
                view.id, view.quantity, view.reason, view.sealed)) {
            widget.setEnabled(!value);
        }
        updateSave();
    }

    private void updateSave() {
        int row = view.lots.getSelectedRow();
        boolean canSave = !busy && service.coQuyenHoanTra() && selectedId(view.issues) != null && row >= 0
                && ((Number) view.lots.getModel().getValueAt(view.lots.convertRowIndexToModel(row), 7)).longValue() > 0;
        view.save.setEnabled(canSave);
    }

    private static String selectedId(JTable table) {
        int row = table.getSelectedRow();
        return row < 0 ? null : (String) table.getModel().getValueAt(table.convertRowIndexToModel(row), 0);
    }

    private static void fill(JTable table, List<Object[]> rows) {
        table.clearSelection();
        DefaultTableModel model = (DefaultTableModel) table.getModel();
        model.setRowCount(0);
        for (Object[] row : rows) model.addRow(row);
    }

    private static String message(Throwable error) {
        if (error instanceof IllegalArgumentException) return error.getMessage();
        if (error instanceof AccessDeniedException) return "Bạn không có quyền hoặc phiên đăng nhập đã kết thúc.";
        if (error instanceof SQLException sql) {
            if (sql.getErrorCode() == 229) return "Tài khoản SQL chưa có quyền cho nghiệp vụ hoàn trả.";
            if (sql.getErrorCode() == 2627 || sql.getErrorCode() == 2601) return "Mã phiếu hoàn trả đã tồn tại.";
        }
        return "Không thể xử lý hoàn trả. Kiểm tra kết nối rồi tải lại dữ liệu.";
    }
}
