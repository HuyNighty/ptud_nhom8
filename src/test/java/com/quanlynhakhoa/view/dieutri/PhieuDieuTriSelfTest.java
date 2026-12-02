package com.quanlynhakhoa.view.dieutri;

import java.math.BigDecimal;
import javax.swing.table.DefaultTableModel;

public final class PhieuDieuTriSelfTest {
    public static void main(String[] args) {
        DefaultTableModel plans = new DefaultTableModel(0, 9);
        plans.addRow(new Object[]{"KH01", "HS01", "BN01", "Bệnh nhân thử", "PK01", "2026-12-02",
                "Điều trị thử", "DANG_THUC_HIEN", "Bác sĩ thử"});
        DefaultTableModel steps = new DefaultTableModel(0, 12);
        steps.addRow(new Object[]{1, "DV1", "Trám răng", "16", "2026-12-10", null, null,
                "CHUA_THUC_HIEN", null, null, BigDecimal.valueOf(125000), null});
        steps.addRow(new Object[]{2, "DV2", "Tái tạo", "17", "2026-12-12", null, null,
                "CHO_DONG_Y", null, null, null, BigDecimal.valueOf(75000)});
        steps.addRow(new Object[]{3, "DV3", "Hạng mục cũ", "18", "2026-12-11", null, null,
                "DA_THUC_HIEN", null, null, null, null});
        steps.addRow(new Object[]{4, "DV4", "Đã hủy", "19", "2026-12-14", null, null,
                "DA_HUY", null, null, BigDecimal.valueOf(100000), null});

        String preview = PhieuDieuTri.taoNoiDung(plans, 0, steps);
        for (String required : new String[]{"Bệnh nhân thử (BN01)", "KH01", "Trám răng", "2026-12-10",
                "Giá đã chốt: 125.000 đ", "Giá tham khảo: 75.000 đ", "Tổng dự kiến: 200.000 đ",
                "chưa gồm hạng mục thiếu giá lịch sử"}) {
            if (!preview.contains(required)) throw new AssertionError("Missing print field: " + required);
        }
        System.out.println("PASS: Treatment print preview, frozen and quoted prices, and total.");
    }
}
