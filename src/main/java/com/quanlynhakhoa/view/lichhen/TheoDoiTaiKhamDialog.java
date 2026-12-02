package com.quanlynhakhoa.view.lichhen;

import com.quanlynhakhoa.entity.LichHen;
import java.awt.Component;
import java.awt.Dimension;
import java.util.List;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

public final class TheoDoiTaiKhamDialog {
    private TheoDoiTaiKhamDialog() { }

    public static void hien(Component parent, List<Object[]> rows) {
        if (rows.isEmpty()) {
            JOptionPane.showMessageDialog(parent, "Không có lịch cần theo dõi trong phạm vi này.");
            return;
        }
        Object[] columns = {"Mã kế hoạch", "Mã BN", "Bệnh nhân", "Ngày dự kiến", "Giờ tái khám", "Trạng thái lịch"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        LocalDateTime now = LocalDateTime.now();
        for (Object[] row : rows) {
            LichHen lich = new LichHen();
            lich.setTrangThai((String) row[5]);
            String status = row[5] == null ? "Chưa đặt" : lich.getTrangThaiHienThi();
            LocalDateTime time = (LocalDateTime) row[4];
            if (time != null && time.isBefore(now) && lich.laDaDat()) status = "Quá hẹn · " + status;
            model.addRow(new Object[]{row[0], row[1], row[2], row[3],
                    time == null ? "" : time.format(format), status});
        }
        JTable table = new JTable(model);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(800, 300));
        JOptionPane.showMessageDialog(parent, scroll, "Theo dõi tái khám", JOptionPane.PLAIN_MESSAGE);
    }
}
