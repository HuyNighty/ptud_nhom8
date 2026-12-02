package com.quanlynhakhoa.view.kho;

import com.quanlynhakhoa.view.kho.lohang.LoHangPanel;
import com.quanlynhakhoa.view.kho.nhacungcap.NhaCungCapPanel;
import com.quanlynhakhoa.view.kho.thuoc.ThuocPanel;
import com.quanlynhakhoa.view.kho.vattu.VatTuPanel;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.view.kho.quytrinh.QuyTrinhKhoPanel;
import javax.swing.JButton;
import java.awt.BorderLayout;
import java.util.Objects;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

/** Feature panel duy nhất đăng ký với Core cho Module.INVENTORY. */
public final class KhoPanel extends JPanel {
    private final DesktopSession phienDangNhap;
    private final JTabbedPane tabbedPane = new JTabbedPane();
    private final boolean[] daKhoiTao = new boolean[4];
    private final JPanel workflowTab = new JPanel(new BorderLayout());
    private QuyTrinhKhoPanel workflow;

    public KhoPanel(DesktopSession phienDangNhap) {
        this.phienDangNhap = Objects.requireNonNull(phienDangNhap, "phienDangNhap");
        setLayout(new BorderLayout());
        tabbedPane.addTab("Thuốc", new JPanel());
        tabbedPane.addTab("Vật tư", new JPanel());
        tabbedPane.addTab("Nhà cung cấp", new JPanel());
        tabbedPane.addTab("Lô hàng", new JPanel());
        if (new AuthorizationService(new RolePermissionPolicy()).can(phienDangNhap, Quyen.INVENTORY_MANAGE)) {
            tabbedPane.addTab("Nhập / xuất / kiểm kê", workflowTab);
            JPanel shortcuts = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING));
            JButton receipt = new JButton("Nhập kho");
            JButton issue = new JButton("Xuất kho");
            receipt.addActionListener(event -> openOverviewSection("receipt"));
            issue.addActionListener(event -> openOverviewSection("issue"));
            shortcuts.add(receipt);
            shortcuts.add(issue);
            add(shortcuts, BorderLayout.NORTH);
        }
        add(tabbedPane, BorderLayout.CENTER);
        tabbedPane.addChangeListener(event -> {
            if (tabbedPane.getSelectedComponent() == workflowTab) openWorkflow();
            else khoiTaoTab(tabbedPane.getSelectedIndex());
        });
        khoiTaoTab(0);
    }

    public void openOverviewSection(String section) {
        if (section == null) return;
        switch (section) {
            case "lots" -> tabbedPane.setSelectedIndex(3);
            case "low-supply" -> tabbedPane.setSelectedIndex(1);
            case "low" -> tabbedPane.setSelectedIndex(0);
            case "receipt", "issue", "stocktake", "supply", "internal-return", "supplier-return" -> {
                if (tabbedPane.indexOfComponent(workflowTab) < 0) return;
                tabbedPane.setSelectedComponent(workflowTab);
                openWorkflow();
                workflow.openSection(section);
            }
            default -> { }
        }
    }

    private void openWorkflow() {
        if (workflow != null) return;
        workflow = new QuyTrinhKhoPanel(phienDangNhap);
        com.quanlynhakhoa.view.hethong.AppTheme.apply(workflow);
        workflowTab.add(workflow, BorderLayout.CENTER);
    }

    private void khoiTaoTab(int chiSo) {
        if (chiSo < 0 || chiSo >= daKhoiTao.length || daKhoiTao[chiSo]) return;
        daKhoiTao[chiSo] = true;
        JPanel panel = switch (chiSo) {
            case 0 -> new ThuocPanel(phienDangNhap);
            case 1 -> new VatTuPanel(phienDangNhap);
            case 2 -> new NhaCungCapPanel(phienDangNhap);
            case 3 -> new LoHangPanel(phienDangNhap);
            default -> throw new IllegalArgumentException("Tab inventory không hợp lệ: " + chiSo);
        };
        com.quanlynhakhoa.view.hethong.AppTheme.apply(panel);
        tabbedPane.setComponentAt(chiSo, panel);
    }
}
