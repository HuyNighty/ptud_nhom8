package com.quanlynhakhoa.controller.kho.hopcapcuu;

import com.quanlynhakhoa.model.kho.DongKiemTraCapCuu;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.service.kho.hopcapcuu.HopCapCuuService;
import com.quanlynhakhoa.view.kho.hopcapcuu.HopCapCuuPanel;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

public final class HopCapCuuController {
    private final HopCapCuuPanel view;
    private final HopCapCuuService service;
    private boolean busy;
    private boolean catalogReady;
    private boolean loadingHistory;
    private int detailRequest;

    public HopCapCuuController(HopCapCuuPanel view, HopCapCuuService service) {
        this.view = view;
        this.service = service;
        view.refreshCatalog().addActionListener(e -> loadCatalog());
        view.refreshHistory().addActionListener(e -> loadHistory());
        view.save().addActionListener(e -> save());
        view.history().getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) loadSelectedDetail();
        });
        view.tabs().addChangeListener(e -> {
            if (view.tabs().getSelectedIndex() == 1) loadHistory();
        });
        loadCatalog();
    }

    private void loadCatalog() {
        if (busy) return;
        setBusy(true);
        view.catalogStatus().setText("Đang tải danh mục…");
        async(service::danhMuc, rows -> {
            view.catalogModel().setRowCount(0);
            for (Object[] row : rows) {
                view.catalogModel().addRow(new Object[]{row[0], row[1], row[2], row[3], row[4], row[5],
                        "", "", row[6], Boolean.TRUE.equals(row[7]) ? "Có" : ""});
            }
            catalogReady = !rows.isEmpty();
            view.catalogStatus().setText(catalogReady ? "Đã tải " + rows.size() + " mục đang áp dụng."
                    : "Chưa có mục cấp cứu đang áp dụng. Cần cấu hình danh mục trước khi kiểm tra.");
            setBusy(false);
        }, failure -> {
            catalogReady = false;
            view.catalogStatus().setText(message("Không tải được danh mục", failure));
            setBusy(false);
        });
    }

    private void loadHistory() {
        if (loadingHistory) return;
        loadingHistory = true;
        view.refreshHistory().setEnabled(false);
        view.historyStatus().setText("Đang tải lịch sử…");
        async(service::lichSu, rows -> {
            view.history().clearSelection();
            loadSelectedDetail();
            for (Object[] row : rows) {
                if ("DAT".equals(row[3])) row[3] = "Đạt";
                else if ("CAN_BO_SUNG".equals(row[3])) row[3] = "Cần bổ sung";
            }
            fill(view.historyModel(), rows);
            view.historyStatus().setText(rows.isEmpty() ? "Chưa có lần kiểm tra nào." : "Đã tải " + rows.size() + " lần kiểm tra gần nhất.");
            finishHistory();
        }, failure -> {
            view.historyStatus().setText(message("Không tải được lịch sử", failure));
            finishHistory();
        });
    }

    private void finishHistory() {
        loadingHistory = false;
        view.refreshHistory().setEnabled(true);
    }

    private void loadSelectedDetail() {
        int request = ++detailRequest;
        view.detailModel().setRowCount(0);
        int row = view.history().getSelectedRow();
        if (row < 0) {
            view.detailStatus().setText("Chọn một lần kiểm tra để xem chi tiết.");
            return;
        }
        String id = (String) view.historyModel().getValueAt(view.history().convertRowIndexToModel(row), 0);
        view.detailStatus().setText("Đang tải chi tiết lần kiểm tra " + id + "…");
        async(() -> service.chiTiet(id), rows -> {
            if (request != detailRequest) return;
            for (Object[] line : rows) line[4] = Boolean.TRUE.equals(line[4]) ? "Đạt" : "Cần bổ sung";
            fill(view.detailModel(), rows);
            view.detailStatus().setText(rows.isEmpty() ? "Lần kiểm tra này chưa có chi tiết." : "Chi tiết lần kiểm tra " + id);
        }, failure -> {
            if (request == detailRequest) view.detailStatus().setText(message("Không tải được chi tiết", failure));
        });
    }

    private void save() {
        if (busy || !catalogReady) return;
        if (view.catalog().isEditing() && !view.catalog().getCellEditor().stopCellEditing()) return;
        List<DongKiemTraCapCuu> lines = new ArrayList<>();
        DefaultTableModel model = view.catalogModel();
        try {
            for (int row = 0; row < model.getRowCount(); row++) {
                String code = (String) model.getValueAt(row, 0);
                int quantity = quantity(cell(model, row, 6), code);
                String text = cell(model, row, 7);
                LocalDate expiry;
                try {
                    expiry = text.isEmpty() ? null : LocalDate.parse(text);
                } catch (DateTimeParseException invalid) {
                    throw new IllegalArgumentException("Hạn thực tế của mục " + code + " phải theo dạng yyyy-MM-dd.");
                }
                lines.add(new DongKiemTraCapCuu(code, quantity, expiry));
            }
        } catch (IllegalArgumentException invalid) {
            view.catalogStatus().setText(invalid.getMessage());
            return;
        }
        String id = view.checkId().getText();
        String note = view.note().getText();
        setBusy(true);
        view.catalogStatus().setText("Đang lưu lần kiểm tra…");
        async(() -> {
            service.ghiKiemTra(id, note, lines);
            return null;
        }, ignored -> {
            view.checkId().setText("");
            view.note().setText("");
            for (int row = 0; row < model.getRowCount(); row++) {
                model.setValueAt("", row, 6);
                model.setValueAt("", row, 7);
            }
            view.catalogStatus().setText("Đã lưu lần kiểm tra. Xem kết quả trong tab Lịch sử kiểm tra.");
            setBusy(false);
        }, failure -> {
            view.catalogStatus().setText(message("Không lưu được lần kiểm tra", failure));
            setBusy(false);
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        view.catalog().setEnabled(!value);
        view.checkId().setEnabled(!value);
        view.note().setEnabled(!value);
        view.refreshCatalog().setEnabled(!value);
        view.save().setEnabled(!value && catalogReady);
    }

    private static String cell(DefaultTableModel model, int row, int column) {
        Object value = model.getValueAt(row, column);
        return value == null ? "" : value.toString().trim();
    }

    private static int quantity(String text, String code) {
        try {
            int value = Integer.parseInt(text);
            if (value >= 0) return value;
        } catch (NumberFormatException invalid) {
            // Give a field-specific message for empty, non-integer and out-of-range input.
        }
        throw new IllegalArgumentException("Nhập số lượng thực tế là số nguyên không âm cho mục " + code + ".");
    }

    private static String message(String action, Throwable failure) {
        if (failure instanceof AccessDeniedException) return action + ". Phiên đã hết hạn hoặc bạn không có quyền.";
        if (failure instanceof IllegalArgumentException) return failure.getMessage();
        if (failure instanceof SQLException sql) {
            if (sql.getErrorCode() == 229) return action + ". Tài khoản SQL chưa có quyền cho hộp cấp cứu.";
            if (sql.getErrorCode() == 2627 || sql.getErrorCode() == 2601)
                return action + ". Mã kiểm tra đã tồn tại. Hãy nhập mã khác.";
        }
        return action + ". Kiểm tra kết nối và thử lại.";
    }

    private static void fill(DefaultTableModel model, List<Object[]> rows) {
        model.setRowCount(0);
        for (Object[] row : rows) model.addRow(row);
    }

    private static <T> void async(Callable<T> task, Consumer<T> success, Consumer<Throwable> failure) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    success.accept(get());
                } catch (ExecutionException e) {
                    failure.accept(e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failure.accept(e);
                }
            }
        }.execute();
    }
}
