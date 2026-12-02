package com.quanlynhakhoa.view.nhansu;

import com.quanlynhakhoa.config.tinhnang.RefreshableFeature;
import com.quanlynhakhoa.dao.nhansu.DanhGiaNhanSuDao.Row;
import com.quanlynhakhoa.dao.nhansu.DanhGiaNhanSuDao.Score;
import com.quanlynhakhoa.model.lichlamviec.NhanVienChon;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.service.nhansu.DanhGiaNhanSuService;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public final class DanhGiaNhanSuPanel extends JPanel implements RefreshableFeature {
    private final DanhGiaNhanSuService service;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Kỳ", "Nhân viên", "Người đánh giá", "Ngày đánh giá", "Điểm TB", "Trạng thái"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JButton reload = new JButton("Tải lại");
    private final JButton create = new JButton("Lập đánh giá");
    private final JButton edit = new JButton("Sửa / Gửi đánh giá");
    private final JButton details = new JButton("Xem chi tiết");
    private final JComboBox<String> period = new JComboBox<>();
    private final JLabel status = new JLabel(" ");
    private List<Row> history = List.of();
    private List<Row> visible = List.of();
    private List<NhanVienChon> employees = List.of();
    private boolean busy;
    private boolean updatingPeriods;

    public DanhGiaNhanSuPanel(DesktopSession session) {
        this(new DanhGiaNhanSuService(session));
        SwingUtilities.invokeLater(this::refreshData);
    }

    public DanhGiaNhanSuPanel(DanhGiaNhanSuService service) {
        super(new BorderLayout(0, 8));
        this.service = service;
        setBorder(new EmptyBorder(16, 18, 16, 18));
        var actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(new JLabel("Kỳ đánh giá"));
        actions.add(period);
        period.addItem("Tất cả");
        actions.add(reload);
        if (service.canManage()) {
            actions.add(create);
            actions.add(edit);
        }
        actions.add(details);
        add(actions, BorderLayout.NORTH);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        table.getSelectionModel().addListSelectionListener(e -> buttons());
        period.addActionListener(e -> { if (!updatingPeriods) render(); });
        reload.addActionListener(e -> refreshData());
        create.addActionListener(e -> compose(null));
        edit.addActionListener(e -> { Row row = selected(); if (editable(row)) compose(row); });
        details.addActionListener(e -> showDetails());
        buttons();
    }

    @Override public void refreshData() {
        if (busy) return;
        if (!service.isActive()) {
            clear();
            status.setText("Phiên đăng nhập đã kết thúc.");
            return;
        }
        run("Đang tải đánh giá…", service::list, result -> {
            history = result.rows();
            employees = result.employees();
            String selectedPeriod = (String) period.getSelectedItem();
            updatingPeriods = true;
            period.removeAllItems();
            period.addItem("Tất cả");
            history.stream().map(row -> row.evaluation().getKyDanhGia()).distinct().forEach(period::addItem);
            if (selectedPeriod != null) period.setSelectedItem(selectedPeriod);
            updatingPeriods = false;
            render();
        });
    }

    private void clear() {
        history = List.of();
        employees = List.of();
        updatingPeriods = true;
        period.removeAllItems();
        period.addItem("Tất cả");
        updatingPeriods = false;
        render();
    }

    private void render() {
        String filter = (String) period.getSelectedItem();
        visible = history.stream()
                .filter(row -> "Tất cả".equals(filter) || row.evaluation().getKyDanhGia().equals(filter))
                .toList();
        model.setRowCount(0);
        for (Row row : visible) {
            var review = row.evaluation();
            model.addRow(new Object[]{review.getKyDanhGia(), row.employee(), row.evaluator(),
                    review.getNgayDanhGia(), review.getDiem(), "DA_GUI".equals(review.getTrangThai()) ? "Đã gửi" : "Nháp"});
        }
        String message = visible.isEmpty() ? "Chưa có đánh giá." : visible.size() + " đánh giá";
        if (service.canManage() && employees.isEmpty()) {
            message += " Không có nhân viên phù hợp hoặc tài khoản chưa liên kết hồ sơ người đánh giá.";
        }
        status.setText(message);
        buttons();
    }

    private Row selected() {
        int index = table.getSelectedRow();
        if (index < 0) return null;
        int modelIndex = table.convertRowIndexToModel(index);
        return modelIndex < visible.size() ? visible.get(modelIndex) : null;
    }

    private boolean editable(Row row) {
        return row != null && row.canEdit() && DanhGiaNhanSuService.periods()
                .contains(row.evaluation().getKyDanhGia());
    }

    private void buttons() {
        boolean ready = !busy && service.isActive();
        Row row = selected();
        reload.setEnabled(ready);
        period.setEnabled(ready);
        table.setEnabled(ready);
        create.setEnabled(ready && service.canManage() && !employees.isEmpty());
        edit.setEnabled(ready && service.canManage() && editable(row));
        details.setEnabled(ready && row != null);
    }

    private void compose(Row existing) {
        boolean sent = existing != null && "DA_GUI".equals(existing.evaluation().getTrangThai());
        var employeesBox = new JComboBox<>(employees.toArray(NhanVienChon[]::new));
        var periodsBox = new JComboBox<>(DanhGiaNhanSuService.periods().toArray(String[]::new));
        var fields = new JPanel(new GridLayout(0, 2, 8, 4));
        fields.add(new JLabel("Nhân viên"));
        fields.add(existing == null ? employeesBox : new JLabel(existing.employee()));
        fields.add(new JLabel("Tháng đánh giá (yyyy-MM)"));
        fields.add(existing == null ? periodsBox : new JLabel(existing.evaluation().getKyDanhGia()));
        var scores = new ArrayList<JComboBox<Integer>>();
        var total = new JLabel("—");
        Runnable updateTotal = () -> {
            List<Integer> points = readScores(scores);
            total.setText(points.stream().anyMatch(java.util.Objects::isNull) ? "—" : DanhGiaNhanSuService.calculateAverage(points).toPlainString());
        };
        for (String criterion : DanhGiaNhanSuService.CRITERIA) {
            var score = new JComboBox<>(new Integer[]{1, 2, 3, 4, 5});
            score.setSelectedIndex(-1);
            int order = scores.size() + 1;
            if (existing != null) {
                existing.scores().stream().filter(value -> value.order() == order).findFirst()
                        .ifPresent(value -> score.setSelectedItem(value.points()));
            }
            fields.add(new JLabel(criterion));
            fields.add(score);
            scores.add(score);
        }
        scores.forEach(box -> box.addActionListener(e -> updateTotal.run()));
        updateTotal.run();
        fields.add(new JLabel("Điểm trung bình"));
        fields.add(total);
        fields.add(new JLabel("Nhận xét"));

        var comment = notes(existing == null ? "" : existing.evaluation().getNhanXet());
        var form = new JPanel(new BorderLayout(0, 6));
        form.add(fields, BorderLayout.NORTH);
        form.add(new JScrollPane(comment), BorderLayout.CENTER);
        Object[] options = sent
                ? new Object[]{"Lưu chỉnh sửa", "Đóng"}
                : new Object[]{"Lưu nháp", "Gửi đánh giá", "Đóng"};
        while (true) {
            int chosen = JOptionPane.showOptionDialog(this, form, "Đánh giá nhân sự",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
            if (chosen < 0 || chosen == options.length - 1) return;
            boolean submit = sent || chosen == 1;
            List<Integer> points = readScores(scores);
            String note = comment.getText();
            try {
                DanhGiaNhanSuService.calculateAverage(points);
                if (note.strip().length() > 1000) throw new IllegalArgumentException("Nhận xét tối đa 1000 ký tự.");
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage());
                continue;
            }
            if (submit && !sent && JOptionPane.showConfirmDialog(this, "Xác nhận gửi đánh giá cho nhân viên?",
                    "Gửi đánh giá", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) continue;
            String id = existing == null ? null : existing.evaluation().getMaDanhGia();
            String employee = existing == null ? ((NhanVienChon) employeesBox.getSelectedItem()).id() : null;
            String month = existing == null ? (String) periodsBox.getSelectedItem() : existing.evaluation().getKyDanhGia();
            run("Đang lưu đánh giá…", () -> {
                if (sent) service.reviseSent(id, month, points, note);
                else service.save(id, employee, month, points, note, submit);
                return null;
            }, ignored -> refreshData());
            return;
        }
    }

    private static List<Integer> readScores(List<JComboBox<Integer>> scores) {
        return scores.stream().map(box -> (Integer) box.getSelectedItem()).toList();
    }

    private void showDetails() {
        Row row = selected();
        if (row == null) return;
        StringBuilder text = new StringBuilder();
        for (Score score : row.scores()) {
            text.append(score.criterion()).append(" — ").append(score.points()).append("/5\n");
        }
        text.append("\nNhận xét\n").append(java.util.Objects.toString(row.evaluation().getNhanXet(), ""));
        var area = notes(text.toString());
        area.setEditable(false);
        area.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(area),
                row.employee() + " — " + row.evaluation().getKyDanhGia(), JOptionPane.INFORMATION_MESSAGE);
    }

    private static JTextArea notes(String value) {
        var area = new JTextArea(value, 7, 38);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private <T> void run(String message, Callable<T> task, Consumer<T> success) {
        busy = true;
        buttons();
        status.setText(message);
        TacVuNhanSu.run(task, result -> {
            busy = false;
            buttons();
            if (service.isActive()) success.accept(result);
            else refreshData();
        }, error -> {
            busy = false;
            if (!service.isActive()) clear();
            buttons();
            status.setText(error);
        });
    }
}
