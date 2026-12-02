package com.quanlynhakhoa.controller.kho.cungung;

import com.quanlynhakhoa.view.kho.cungung.YeuCauCungUngPanel;
import com.quanlynhakhoa.service.kho.cungung.YeuCauCungUngService;

import com.quanlynhakhoa.model.kho.DongYeuCauCungUng;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

public final class YeuCauCungUngController {
    private final YeuCauCungUngPanel view;
    private final YeuCauCungUngService service;

    public YeuCauCungUngController(YeuCauCungUngPanel view, YeuCauCungUngService service) {
        this.view = view;
        this.service = service;
        if (view.isManagerMode()) {
            view.refreshManager().addActionListener(e -> loadManager());
            view.approve().addActionListener(e -> approve());
            view.reject().addActionListener(e -> reject());
            view.issue().addActionListener(e -> issue());
            view.history().addActionListener(e -> history());
            view.managerTable().getSelectionModel().addListSelectionListener(e -> {
                if (!e.getValueIsAdjusting()) loadSelectedDetails();
            });
            loadManager();
        } else {
            view.addLine().addActionListener(e -> addLine());
            view.removeLine().addActionListener(e -> removeLine());
            view.create().addActionListener(e -> create());
            view.refreshMine().addActionListener(e -> loadMine());
            view.tabs().addChangeListener(e -> {
                if (view.tabs().getSelectedIndex() == 1) loadMine();
            });
            loadMine();
        }
    }

    private void addLine() {
        try {
            String type = (String) view.itemType().getSelectedItem(), code = view.itemCode().getText().trim().toUpperCase();
            int qty = Integer.parseInt(view.quantity().getText().trim());
            if (code.isBlank() || qty <= 0) throw new IllegalArgumentException("Nhập mã mặt hàng và số lượng lớn hơn 0.");
            view.draftModel().addRow(new Object[]{type, code, qty});
            view.itemCode().setText("");
            view.quantity().setText("1");
        } catch (RuntimeException error) {
            view.showError(error);
        }
    }

    private void removeLine() {
        int row = view.draftTable().getSelectedRow();
        if (row >= 0) view.draftModel().removeRow(view.draftTable().convertRowIndexToModel(row));
    }

    private void create() {
        List<DongYeuCauCungUng> lines = new ArrayList<>();
        for (int i = 0; i < view.draftModel().getRowCount(); i++) {
            lines.add(new DongYeuCauCungUng(String.valueOf(view.draftModel().getValueAt(i, 0)), String.valueOf(view.draftModel().getValueAt(i, 1)), Integer.parseInt(String.valueOf(view.draftModel().getValueAt(i, 2)))));
        }
        String id = view.requestId().getText(), reason = view.reason().getText();
        async(() -> {
            service.taoYeuCau(id, reason, lines);
            return null;
        }, ignored -> {
            view.draftModel().setRowCount(0);
            view.requestId().setText("");
            view.reason().setText("");
            loadMine();
            JOptionPane.showMessageDialog(view, "Đã gửi yêu cầu cấp phát.");
        });
    }

    private void loadMine() {
        async(service::danhSachCuaToi, rows -> fill(view.mineModel(), rows));
    }

    private void loadManager() {
        async(service::danhSachChoKho, rows -> fill(view.managerModel(), rows));
    }

    private void loadSelectedDetails() {
        String id = view.selectedManagerId();
        if (id == null) {
            view.detailModel().setRowCount(0);
            return;
        }
        async(() -> service.chiTiet(id), rows -> fill(view.detailModel(), rows));
    }

    private void approve() {
        String id = view.selectedManagerId();
        if (id == null) {
            view.showError(new IllegalArgumentException("Chọn yêu cầu cần duyệt."));
            return;
        }
        async(() -> {
            service.duyet(id);
            return null;
        }, x -> {
            loadManager();
            JOptionPane.showMessageDialog(view, "Đã duyệt yêu cầu.");
        });
    }

    private void reject() {
        String id = view.selectedManagerId();
        if (id == null) {
            view.showError(new IllegalArgumentException("Chọn yêu cầu cần từ chối."));
            return;
        }
        String reason = JOptionPane.showInputDialog(view, "Lý do từ chối:", "Từ chối yêu cầu", JOptionPane.QUESTION_MESSAGE);
        if (reason == null) return;
        async(() -> {
            service.tuChoi(id, reason);
            return null;
        }, x -> {
            loadManager();
            JOptionPane.showMessageDialog(view, "Đã từ chối yêu cầu.");
        });
    }

    private void issue() {
        String id = view.selectedManagerId();
        if (id == null) { view.showError(new IllegalArgumentException("Chọn yêu cầu cần cấp phát.")); return; }
        String voucher = view.voucherId().getText(), dept = view.department().getText();
        String receiver = view.receiver().getText(), reason = view.issueReason().getText();
        async(() -> service.goiY(id), plan -> {
            if (!id.equals(view.selectedManagerId())) return;
            if (plan.isEmpty()) { view.showError(new IllegalArgumentException("Không còn lô đủ điều kiện để cấp.")); return; }
            String rows = plan.stream().map(a -> "Dòng " + a.line() + " · Lô " + a.lot() + " · SL " + a.quantity())
                    .collect(java.util.stream.Collectors.joining("\n"));
            javax.swing.JTextArea preview = new javax.swing.JTextArea(rows, 12, 40);
            preview.setEditable(false);
            if (JOptionPane.showConfirmDialog(view, new javax.swing.JScrollPane(preview),
                    "Xác nhận phân bổ FEFO (phần thiếu còn chờ cấp)", JOptionPane.OK_CANCEL_OPTION)
                    != JOptionPane.OK_OPTION) return;
            async(() -> service.capPhat(id, voucher, dept, receiver, reason, plan), partial -> {
                loadManager();
                view.detailModel().setRowCount(0);
                JOptionPane.showMessageDialog(view, partial ? "Đã cấp một phần. Phần thiếu vẫn còn chờ cấp."
                        : "Đã cấp đủ và cập nhật tồn kho.");
            });
        });
    }

    private void history() {
        String id = view.selectedManagerId();
        if (id == null) return;
        async(() -> service.lichSuCapPhat(id), rows -> {
            javax.swing.JTextArea history = new javax.swing.JTextArea(rows.isEmpty() ? "Chưa có lần cấp nào."
                    : String.join("\n", rows), 12, 40);
            history.setEditable(false);
            JOptionPane.showMessageDialog(view, new javax.swing.JScrollPane(history), "Lịch sử cấp theo lô", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private static void fill(DefaultTableModel model, List<Object[]> rows) {
        model.setRowCount(0);
        for (Object[] row : rows) model.addRow(row);
    }

    private <T> void async(Callable<T> task, Consumer<T> success) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    success.accept(get());
                } catch (Exception e) {
                    Throwable r = e;
                    while (r.getCause() != null) r = r.getCause();
                    view.showError(r);
                }
            }
        }.execute();
    }
}
