package com.quanlynhakhoa.view.dieutri;

import java.awt.Component;
import java.awt.print.PrinterException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.table.TableModel;

public final class PhieuDieuTri {
    private PhieuDieuTri() { }

    static String tien(BigDecimal gia) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(gia) + " đ";
    }

    public static void hien(Component parent, TableModel plans, int row, TableModel steps) {
        JTextArea noiDung = new JTextArea(taoNoiDung(plans, row, steps), 23, 62);
        noiDung.setEditable(false);
        noiDung.setLineWrap(true);
        noiDung.setWrapStyleWord(true);
        noiDung.setCaretPosition(0);
        Object[] options = {"In…", "Đóng"};
        if (JOptionPane.showOptionDialog(parent, new JScrollPane(noiDung), "Xem trước phiếu điều trị",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[1]) == 0) {
            try {
                noiDung.print();
            } catch (PrinterException error) {
                JOptionPane.showMessageDialog(parent, "Không in được phiếu điều trị.", "In phiếu",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    static String taoNoiDung(TableModel plans, int row, TableModel steps) {
        StringBuilder text = new StringBuilder("PHIẾU KẾ HOẠCH ĐIỀU TRỊ\n\n");
        text.append("Bệnh nhân: ").append(plans.getValueAt(row, 3))
                .append(" (").append(plans.getValueAt(row, 2)).append(")\n")
                .append("Hồ sơ: ").append(plans.getValueAt(row, 1))
                .append("  ·  Kế hoạch: ").append(plans.getValueAt(row, 0)).append('\n')
                .append("Ngày lập: ").append(plans.getValueAt(row, 5))
                .append("  ·  Bác sĩ: ").append(plans.getValueAt(row, 8)).append('\n')
                .append("Trạng thái: ").append(KeHoachDieuTriPanel.nhanTrangThai(plans.getValueAt(row, 7))).append('\n')
                .append("Mục tiêu: ").append(plans.getValueAt(row, 6)).append("\n\n");
        for (int i = 0; i < steps.getRowCount(); i++) {
            text.append(i + 1).append(". ").append(steps.getValueAt(i, 2))
                    .append(" · Răng: ").append(steps.getValueAt(i, 3))
                    .append(" · Dự kiến: ").append(steps.getValueAt(i, 4))
                    .append(" · ").append(KeHoachDieuTriPanel.nhanTrangThai(steps.getValueAt(i, 7))).append('\n');
            BigDecimal frozen = (BigDecimal) steps.getValueAt(i, 10);
            BigDecimal quote = (BigDecimal) steps.getValueAt(i, 11);
            if (frozen != null) text.append("   Giá đã chốt: ").append(tien(frozen)).append('\n');
            else if (quote != null) text.append("   Giá tham khảo: ").append(tien(quote)).append('\n');
            else text.append("   Giá chưa lưu\n");
        }
        return text.append('\n').append(tongGia(steps)).toString();
    }

    static String tongGia(TableModel steps) {
        BigDecimal total = BigDecimal.ZERO;
        boolean historicalPriceMissing = false;
        for (int i = 0; i < steps.getRowCount(); i++) {
            if ("DA_HUY".equals(steps.getValueAt(i, 7))) continue;
            BigDecimal frozen = (BigDecimal) steps.getValueAt(i, 10);
            BigDecimal quote = (BigDecimal) steps.getValueAt(i, 11);
            if (frozen != null) total = total.add(frozen);
            else if (quote != null) total = total.add(quote);
            else historicalPriceMissing = true;
        }
        return "Tổng dự kiến: " + tien(total)
                + (historicalPriceMissing ? " (chưa gồm hạng mục thiếu giá lịch sử)" : "");
    }
}
