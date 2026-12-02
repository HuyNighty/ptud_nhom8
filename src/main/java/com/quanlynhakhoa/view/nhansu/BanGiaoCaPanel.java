package com.quanlynhakhoa.view.nhansu;

import com.quanlynhakhoa.config.tinhnang.RefreshableFeature;
import com.quanlynhakhoa.dao.nhansu.BanGiaoCaDao.Assignment;
import com.quanlynhakhoa.dao.nhansu.BanGiaoCaDao.Choice;
import com.quanlynhakhoa.dao.nhansu.BanGiaoCaDao.Row;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.service.nhansu.BanGiaoCaService;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

public final class BanGiaoCaPanel extends JPanel implements RefreshableFeature {
    private final BanGiaoCaService service;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Ngày", "Người giao", "Ca giao", "Người nhận", "Ca nhận", "Trạng thái", "Chênh lệch"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JCheckBox all = new JCheckBox("Lịch sử toàn bộ");
    private final JButton create = new JButton("Tạo bàn giao");
    private final JButton confirm = new JButton("Xác nhận nhận");
    private final JButton cancel = new JButton("Hủy bàn giao");
    private final JButton details = new JButton("Xem chi tiết");
    private final JButton reload = new JButton("Tải lại");
    private final JLabel status = new JLabel(" ");
    private List<Row> rows = List.of();
    private boolean busy;

    public BanGiaoCaPanel(DesktopSession session) {
        this(new BanGiaoCaService(session));
        SwingUtilities.invokeLater(this::refreshData);
    }

    public BanGiaoCaPanel(BanGiaoCaService service) {
        super(new BorderLayout(0, 8));
        this.service = service;
        setBorder(new EmptyBorder(16, 18, 16, 18));
        var actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        if (service.canViewAll()) actions.add(all);
        for (JButton button : List.of(reload, create, details, confirm, cancel)) actions.add(button);
        add(actions, BorderLayout.NORTH);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        table.getSelectionModel().addListSelectionListener(e -> buttons());
        reload.addActionListener(e -> refreshData());
        all.addActionListener(e -> refreshData());
        create.addActionListener(e -> selectDay());
        details.addActionListener(e -> showDetails());
        confirm.addActionListener(e -> confirm());
        cancel.addActionListener(e -> cancel());
        buttons();
    }

    @Override public void refreshData() {
        if (busy) return;
        render(List.of());
        if (!service.isActive()) {
            status.setText("Phiên đăng nhập đã kết thúc.");
            return;
        }
        boolean showAll = all.isSelected();
        run("Đang tải bàn giao…", () -> service.list(showAll), result -> {
            render(result);
            status.setText(result.isEmpty() ? "Chưa có bàn giao." : result.size() + " bàn giao");
        });
    }

    private void render(List<Row> result) {
        rows = result;
        model.setRowCount(0);
        for (Row row : rows) {
            var h = row.handover();
            model.addRow(new Object[]{h.getNgay(), row.giver(), row.fromShift(), row.recipient(), row.toShift(),
                    state(h.getTrangThai()), h.isCoChenhLech() ? "Có" : ""});
        }
        buttons();
    }

    private Row selected() {
        int index = table.getSelectedRow();
        if (index < 0) return null;
        int modelIndex = table.convertRowIndexToModel(index);
        return modelIndex < rows.size() ? rows.get(modelIndex) : null;
    }

    private void buttons() {
        boolean ready = !busy && service.isActive();
        Row row = selected();
        all.setEnabled(ready);
        table.setEnabled(ready);
        create.setEnabled(ready);
        reload.setEnabled(ready);
        details.setEnabled(ready && row != null);
        confirm.setEnabled(ready && row != null && row.canConfirm());
        cancel.setEnabled(ready && row != null && row.canCancel());
    }

    private void selectDay() {
        String day = JOptionPane.showInputDialog(this, "Ngày bàn giao (yyyy-MM-dd)", LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString());
        if (day == null) return;
        try {
            LocalDate chosen = LocalDate.parse(day.strip());
            run("Đang tìm ca nhận…", () -> service.choices(chosen), options -> compose(chosen, options));
        } catch (DateTimeParseException e) {
            status.setText("Ngày không hợp lệ. Dùng yyyy-MM-dd.");
        }
    }

    private void compose(LocalDate day, List<Choice> choices) {
        if (choices.isEmpty()) {
            status.setText("Không có ca giao của bạn với người nhận hợp lệ trong ngày đã chọn.");
            return;
        }
        status.setText(" ");
        var giver = new JComboBox<>(choices.stream().map(Choice::giver).distinct().toArray(Assignment[]::new));
        var recipient = new JComboBox<Assignment>();
        var expectedLabel = new JLabel();
        Runnable updateRecipients = () -> {
            recipient.removeAllItems();
            choices.stream().filter(choice -> choice.giver().equals(giver.getSelectedItem()))
                    .map(Choice::recipient).distinct().forEach(recipient::addItem);
            BigDecimal expected = expectedCash(choices, giver.getSelectedItem());
            expectedLabel.setVisible(expected != null);
            if (expected != null) expectedLabel.setText("Tiền mặt dự kiến: " + money(expected));
        };
        giver.addActionListener(e -> updateRecipients.run());
        updateRecipients.run();
        JTextArea content = notes("");
        var discrepancy = new JCheckBox("Có chênh lệch");
        var form = new JPanel(new BorderLayout(0, 6));
        var choicesPanel = new JPanel(new GridLayout(0, 1, 0, 4));
        choicesPanel.add(new JLabel("Ca giao của bạn"));
        choicesPanel.add(giver);
        choicesPanel.add(new JLabel("Người nhận và ca nhận"));
        choicesPanel.add(recipient);
        choicesPanel.add(expectedLabel);
        choicesPanel.add(new JLabel("Nội dung bàn giao"));
        form.add(choicesPanel, BorderLayout.NORTH);
        form.add(new JScrollPane(content), BorderLayout.CENTER);
        form.add(discrepancy, BorderLayout.SOUTH);
        while (JOptionPane.showConfirmDialog(this, form, "Tạo bàn giao", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            String text = content.getText();
            if (valid(text, 1000, true, "Nội dung bàn giao")) {
                String from = ((Assignment) giver.getSelectedItem()).id();
                String to = ((Assignment) recipient.getSelectedItem()).id();
                boolean hasDifference = discrepancy.isSelected();
                BigDecimal expected = expectedCash(choices, giver.getSelectedItem());
                write(() -> { service.create(day, from, to, text, hasDifference, expected); return null; });
                return;
            }
        }
    }

    private static BigDecimal expectedCash(List<Choice> choices, Object giver) {
        return choices.stream().filter(choice -> choice.giver().equals(giver)).findFirst()
                .map(Choice::expectedCash).orElse(null);
    }

    private void confirm() {
        Row row = selected();
        if (row == null || !row.canConfirm()) return;
        var h = row.handover();
        JTextArea note = notes("");
        var discrepancy = new JCheckBox("Có chênh lệch", h.isCoChenhLech());
        discrepancy.setEnabled(!h.isCoChenhLech());
        BigDecimal expected = h.getTienMatDuKien();
        var countedCash = new JTextField(18);
        var fields = new JPanel(new GridLayout(0, 1, 0, 4));
        if (expected != null) {
            fields.add(new JLabel("Tiền mặt dự kiến: " + money(expected)));
            fields.add(new JLabel("Tiền mặt thực đếm (đồng)"));
            fields.add(countedCash);
            var difference = new JLabel("Chênh lệch: —");
            countedCash.getDocument().addDocumentListener(new DocumentListener() {
                private void update() {
                    try {
                        difference.setText("Chênh lệch: " + money(readCounted(countedCash).subtract(expected)));
                    } catch (IllegalArgumentException e) {
                        difference.setText("Chênh lệch: —");
                    }
                }
                @Override public void insertUpdate(DocumentEvent e) { update(); }
                @Override public void removeUpdate(DocumentEvent e) { update(); }
                @Override public void changedUpdate(DocumentEvent e) { update(); }
            });
            fields.add(difference);
        }
        fields.add(discrepancy);
        fields.add(new JLabel("Ghi chú xác nhận (bắt buộc khi có chênh lệch)"));
        var form = new JPanel(new BorderLayout(0, 6));
        form.add(fields, BorderLayout.NORTH);
        form.add(new JScrollPane(note), BorderLayout.CENTER);
        while (JOptionPane.showConfirmDialog(this, form, "Xác nhận nhận bàn giao", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            String text = note.getText();
            try {
                BigDecimal counted = expected == null ? null : readCounted(countedCash);
                boolean hasDifference = discrepancy.isSelected() || (counted != null && counted.compareTo(expected) != 0);
                if (valid(text, 500, hasDifference, "Ghi chú xác nhận")) {
                    write(() -> { service.confirm(h.getMaBanGiao(), hasDifference, text, counted); return null; });
                    return;
                }
            } catch (IllegalArgumentException e) {
                JOptionPane.showMessageDialog(this, e.getMessage());
            }
        }
    }

    private void cancel() {
        Row row = selected();
        if (row == null || !row.canCancel()) return;
        String reason = JOptionPane.showInputDialog(this, "Lý do hủy bàn giao");
        if (reason != null && valid(reason, 300, true, "Lý do hủy")) {
            write(() -> { service.cancel(row.handover().getMaBanGiao(), reason); return null; });
        }
    }

    private void showDetails() {
        Row row = selected();
        if (row == null) return;
        var h = row.handover();
        String text = h.getNoiDung();
        if (h.getTienMatDuKien() != null) {
            text += "\n\nTiền mặt dự kiến: " + money(h.getTienMatDuKien());
            if (h.getTienMatThucDem() != null) {
                text += "\nTiền mặt thực đếm: " + money(h.getTienMatThucDem())
                        + "\nChênh lệch: " + money(h.getChenhLechTienMat());
            }
        }
        if (h.getThoiGianXacNhan() != null) {
            text += "\n\nXác nhận lúc " + h.getThoiGianXacNhan();
            if (h.getGhiChuXacNhan() != null) text += "\n" + h.getGhiChuXacNhan();
        }
        if (h.getLyDoHuy() != null) text += "\n\nLý do hủy: " + h.getLyDoHuy();
        JTextArea area = notes(text);
        area.setEditable(false);
        area.setCaretPosition(0);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Bàn giao " + h.getMaBanGiao(), JOptionPane.INFORMATION_MESSAGE);
    }

    private static BigDecimal readCounted(JTextField field) {
        String text = field.getText().strip();
        if (!text.matches("[0-9]{1,18}")) {
            throw new IllegalArgumentException("Nhập tiền thực đếm bằng số nguyên đồng, tối đa 18 chữ số.");
        }
        return BanGiaoCaService.validateCountedCash(new BigDecimal(text));
    }

    private static String money(BigDecimal amount) {
        return java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("vi-VN")).format(amount) + " đ";
    }

    private void write(Callable<Void> operation) {
        run("Đang lưu bàn giao…", operation, ignored -> refreshData());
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
            if (!service.isActive()) render(List.of());
            buttons();
            status.setText(error);
        });
    }

    private boolean valid(String text, int limit, boolean required, String label) {
        int length = text.strip().length();
        if (length <= limit && (!required || length > 0)) return true;
        JOptionPane.showMessageDialog(this, label + (required ? " phải có 1–" : " tối đa ") + limit + " ký tự.");
        return false;
    }

    private static JTextArea notes(String value) {
        var area = new JTextArea(value, 7, 40);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private static String state(String value) {
        return switch (value) {
            case "CHO_BAN_GIAO" -> "Chờ nhận";
            case "DA_BAN_GIAO" -> "Đã nhận";
            case "DA_HUY" -> "Đã hủy";
            default -> value;
        };
    }
}
