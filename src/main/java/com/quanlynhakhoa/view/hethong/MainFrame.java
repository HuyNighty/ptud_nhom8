package com.quanlynhakhoa.view.hethong;

import com.quanlynhakhoa.model.dieuhuong.DieuHuongChinh;
import com.quanlynhakhoa.config.tinhnang.FeatureBootstrap;
import com.quanlynhakhoa.config.tinhnang.FeatureRegistry;
import com.quanlynhakhoa.enums.Module;
import com.quanlynhakhoa.security.DesktopSession;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;

public final class MainFrame extends JFrame {
    private static final Color NAVY = new Color(29, 61, 102);
    private static final Color BACKGROUND = new Color(245, 248, 252);
    private static final Color INK = new Color(28, 48, 75);
    private static final Color LINE = new Color(221, 231, 242);
    private final DieuHuongChinh model;
    private final DesktopSession session;
    private final FeatureRegistry registry;
    private final Set<Module> loaded = EnumSet.noneOf(Module.class);
    private final Map<Module, JPanel> slots = new EnumMap<>(Module.class);
    private final Map<Module, JPanel> featurePages = new EnumMap<>(Module.class);
    private final Runnable returnToLogin;
    private final CardLayout cards = new CardLayout();
    private final JPanel pnlContent = new JPanel(cards);
    private final Set<Module> phanHeDuocMo;
    private final Map<Module, JMenuItem> links = new EnumMap<>(Module.class);
    private JButton btnTongQuan;

    public MainFrame(DesktopSession session, Runnable returnToLogin) {
        this(session, returnToLogin, FeatureBootstrap.createRegistry());
    }

    public MainFrame(DesktopSession session, Runnable returnToLogin, FeatureRegistry registry) {
        super("Nhóm 8 - Quản lý nha khoa");
        AppTheme.install();
        this.model = new DieuHuongChinh(session);
        this.session = session;
        this.registry = Objects.requireNonNull(registry, "registry");
        this.returnToLogin = Objects.requireNonNull(returnToLogin, "returnToLogin");
        this.phanHeDuocMo = new HashSet<>(model.availableModules());
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1050, 680));
        setSize(1310, 820);
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                model.logout();
            }
        });

        JPanel pnlRoot = new JPanel(new BorderLayout());
        pnlRoot.setBackground(BACKGROUND);
        JPanel pnlNorth = new JPanel(new BorderLayout());
        pnlNorth.add(buildHeader(session), BorderLayout.NORTH);
        pnlNorth.add(buildNavigation(), BorderLayout.SOUTH);
        pnlRoot.add(pnlNorth, BorderLayout.NORTH);

        pnlContent.setBackground(BACKGROUND);
        for (Module module : model.availableModules()) {
            JPanel pnlPage = module == Module.HOME ? new TongQuanPanel(session) : buildPlaceholder(module);
            if(pnlPage instanceof TongQuanPanel dashboard){
                dashboard.setNavigation(this::openFromDashboard);
                featurePages.put(Module.HOME,dashboard);loaded.add(Module.HOME);
            }
            JPanel pnlSlot = new JPanel(new BorderLayout());
            AppTheme.apply(pnlPage);
            pnlSlot.add(scroll(pnlPage), BorderLayout.CENTER);
            slots.put(module, pnlSlot);
            pnlContent.add(pnlSlot, module.name());
        }
        pnlRoot.add(pnlContent, BorderLayout.CENTER);
        setContentPane(pnlRoot);
        navigate(Module.HOME);
    }

    private JPanel buildHeader(DesktopSession session) {
        JPanel pnlHeader = new JPanel(new BorderLayout(20, 0));
        pnlHeader.setBackground(Color.WHITE);
        pnlHeader.setBorder(new EmptyBorder(17, 26, 16, 26));

        JPanel pnlBrand = new JPanel(new BorderLayout(0, 4));
        pnlBrand.setOpaque(false);
        JLabel lblTitle = new JLabel("QUẢN LÝ NHA KHOA  |  NHÓM 8");
        lblTitle.setFont(new Font("SansSerif", Font.BOLD, 20));
        lblTitle.setForeground(NAVY);
        pnlBrand.add(lblTitle, BorderLayout.NORTH);
        pnlHeader.add(pnlBrand, BorderLayout.WEST);

        JPanel pnlRight = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 15, 2));
        pnlRight.setOpaque(false);
        JLabel lblIdentity = new JLabel(session.accountId() + "   ·   " + roleLabel(session));
        lblIdentity.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblIdentity.setForeground(INK);
        pnlRight.add(lblIdentity);
        JButton btnLogout = new JButton("Đăng xuất");
        btnLogout.addActionListener(event -> logout());
        btnLogout.setFocusPainted(false);
        AppTheme.apply(btnLogout);
        pnlRight.add(btnLogout);
        pnlHeader.add(pnlRight, BorderLayout.EAST);
        return pnlHeader;
    }

    /** Menu grouped by five stages of clinic operation; module authorization is unchanged. */
    private JMenuBar buildNavigation() {
        JMenuBar mnuBar = new JMenuBar();
        mnuBar.setBackground(NAVY);
        mnuBar.setOpaque(true);
        mnuBar.setBorder(new EmptyBorder(3, 16, 3, 16));

        btnTongQuan = new JButton("Tổng quan");
        btnTongQuan.setForeground(Color.WHITE);
        btnTongQuan.setBackground(NAVY);
        btnTongQuan.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnTongQuan.setBorder(new EmptyBorder(14, 13, 14, 13));
        btnTongQuan.setFocusPainted(false);
        btnTongQuan.addActionListener(event -> navigate(Module.HOME));
        btnTongQuan.putClientProperty("theme.primary", true);
        AppTheme.applyButtons(btnTongQuan);
        mnuBar.add(btnTongQuan);

        // 1. Tổ chức: cơ cấu nhân sự, tài khoản và danh mục dịch vụ.
        JMenu mnuOrganization = menu("Tổ chức");
        item(mnuOrganization, "Danh sách nhân viên", Module.WORKFORCE);
        item(mnuOrganization, "Tài khoản", Module.ACCOUNTS);
        item(mnuOrganization, "Vai trò", Module.ROLES);
        addIfNotEmpty(mnuBar, mnuOrganization);

        // 2. Kế hoạch: lịch hẹn và thời gian làm việc.
        JMenu mnuPlanning = menu("Kế hoạch");
        item(mnuPlanning, "Danh sách lịch hẹn", Module.APPOINTMENTS);
        item(mnuPlanning, "Lịch làm việc của tôi", Module.MY_SCHEDULE);
        item(mnuPlanning, "Phân công ca", Module.SHIFT_ASSIGNMENTS);
        addIfNotEmpty(mnuBar, mnuPlanning);

        // 3. Tiếp nhận: thông tin ban đầu của bệnh nhân.
        JMenu mnuReception = menu("Tiếp nhận");
        item(mnuReception, "Danh sách bệnh nhân", Module.PATIENTS);
        item(mnuReception, "Tiếp nhận bệnh nhân", Module.RECEPTION);
        addIfNotEmpty(mnuBar, mnuReception);

        // 4. Hoạt động: hồ sơ, khám chữa bệnh, thuốc và vật tư.
        JMenu mnuOperations = menu("Hoạt động");
        item(mnuOperations, "Quản lí dịch vụ", Module.SERVICE_CATALOG);
        item(mnuOperations, "Hồ sơ bệnh án", Module.MEDICAL_RECORDS);
        item(mnuOperations, "Phiếu khám", Module.EXAMINATIONS);
        item(mnuOperations, "Danh mục thuốc & vật tư", Module.INVENTORY);
        item(mnuOperations, "Yêu cầu cấp phát", Module.SUPPLY_REQUESTS);
        item(mnuOperations, "Kiểm tra hộp cấp cứu", Module.EMERGENCY_KIT);
        item(mnuOperations, "Hóa đơn", Module.BILLING);
        item(mnuOperations, "Thanh toán", Module.PAYMENTS);
        item(mnuOperations, "Duyệt hủy hóa đơn", Module.INVOICE_CANCELLATIONS);
        item(mnuOperations, "Kế hoạch điều trị", Module.TREATMENT_PLANS);
        inventoryWorkflow(mnuOperations, "Nhập / xuất kho");
        addIfNotEmpty(mnuBar, mnuOperations);

        // 5. Tổng kết: công nợ và lịch sử thao tác.
        JMenu mnuSummary = menu("Tổng kết");
        item(mnuSummary, "Thống kê doanh thu", Module.REVENUE_REPORTS);
        item(mnuSummary, "Công nợ", Module.DEBTS);
        item(mnuSummary, "Nhật ký thao tác", Module.AUDIT);
        addIfNotEmpty(mnuBar, mnuSummary);
        return mnuBar;
    }

    private JMenu menu(String title) {
        JMenu mnuMenu = new JMenu(title + "  ▾");
        mnuMenu.setForeground(Color.WHITE);
        mnuMenu.setFont(new Font("SansSerif", Font.BOLD, 13));
        mnuMenu.setBorder(new EmptyBorder(13, 13, 13, 13));
        return mnuMenu;
    }

    private void item(JMenu mnuMenu, String text, Module module) {
        if (!phanHeDuocMo.contains(module)) return;
        JMenuItem mniAction = new JMenuItem(text);
        mniAction.setFont(new Font("SansSerif", Font.PLAIN, 13));
        mniAction.setBorder(new EmptyBorder(11, 14, 11, 30));
        mniAction.addActionListener(event -> navigate(module));
        mnuMenu.add(mniAction);
        links.put(module, mniAction);
    }

    private void inventoryWorkflow(JMenu menu, String text) {
        if (!new com.quanlynhakhoa.security.AuthorizationService(
                new com.quanlynhakhoa.security.RolePermissionPolicy())
                .can(session, com.quanlynhakhoa.enums.Quyen.INVENTORY_MANAGE)) return;
        JMenuItem action = new JMenuItem(text);
        action.setFont(new Font("SansSerif", Font.PLAIN, 13));
        action.setBorder(new EmptyBorder(11, 14, 11, 30));
        action.addActionListener(event -> {
            navigate(Module.INVENTORY);
            JPanel page = featurePages.get(Module.INVENTORY);
            if (page instanceof com.quanlynhakhoa.view.kho.KhoPanel inventory) {
                inventory.openOverviewSection("workflow");
            }
        });
        menu.add(action);
    }

    private void pending(JMenu mnuMenu, String text) {
        JMenuItem mniAction = new JMenuItem(text + "  ·  Sắp triển khai");
        mniAction.setFont(new Font("SansSerif", Font.PLAIN, 12));
        mniAction.setEnabled(false);
        mnuMenu.add(mniAction);
    }

    private void addIfNotEmpty(JMenuBar mnuBar, JMenu mnuMenu) {
        boolean hasEnabledItem = false;
        for (int i = 0; i < mnuMenu.getItemCount(); i++) {
            JMenuItem mniItem = mnuMenu.getItem(i);
            if (mniItem != null && mniItem.isEnabled()) hasEnabledItem = true;
        }
        if (hasEnabledItem) mnuBar.add(mnuMenu);
    }

    private JPanel buildPlaceholder(Module module) {
        JPanel pnlPanel = new JPanel(new BorderLayout());
        pnlPanel.setBackground(BACKGROUND);
        pnlPanel.setBorder(new EmptyBorder(38, 40, 38, 40));
        JPanel pnlCard = new JPanel(new BorderLayout(0, 20));
        pnlCard.setBackground(Color.WHITE);
        pnlCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(LINE), new EmptyBorder(34, 34, 34, 34)));
        JLabel lblTitle = new JLabel(labelFor(module));
        lblTitle.setFont(new Font("SansSerif", Font.BOLD, 24));
        lblTitle.setForeground(NAVY);
        pnlCard.add(lblTitle, BorderLayout.NORTH);
        JLabel lblMessage = new JLabel("Chức năng đang được cập nhật.");
        lblMessage.setFont(new Font("SansSerif", Font.PLAIN, 14));
        lblMessage.setForeground(INK);
        pnlCard.add(lblMessage, BorderLayout.CENTER);
        pnlPanel.add(pnlCard, BorderLayout.NORTH);
        return pnlPanel;
    }

    private JScrollPane scroll(JPanel pnlPage) {
        JScrollPane scrPage = new JScrollPane(pnlPage);
        scrPage.setBorder(BorderFactory.createEmptyBorder());
        scrPage.getVerticalScrollBar().setUnitIncrement(16);
        return scrPage;
    }

    private void loadFeature(Module module) {
        if (module == Module.HOME || loaded.contains(module) || !registry.contains(module)) return;
        try {
            JPanel pnlPage = registry.create(session, module);
            featurePages.put(module,pnlPage);
            com.quanlynhakhoa.view.hoadon.HoaDonPanel.PaymentNavigation paymentNavigation=new com.quanlynhakhoa.view.hoadon.HoaDonPanel.PaymentNavigation(){
                public void open(String invoiceId){
                    navigate(Module.PAYMENTS);
                    if(featurePages.get(Module.PAYMENTS) instanceof com.quanlynhakhoa.view.hoadon.ThanhToanPanel payments)payments.openInvoice(invoiceId);
                }
            };
            if(pnlPage instanceof com.quanlynhakhoa.view.hoadon.HoaDonPanel invoices)invoices.setPaymentNavigation(paymentNavigation);
            if(pnlPage instanceof com.quanlynhakhoa.view.hoadon.CongNoPanel debts)debts.setPaymentNavigation(paymentNavigation);
            JPanel pnlSlot = slots.get(module);
            pnlSlot.removeAll();
            // Responsive business pages own their table/long-content scrolling.
            pnlSlot.add(pnlPage instanceof com.quanlynhakhoa.config.tinhnang.RefreshableFeature
                    ? pnlPage : scroll(pnlPage), BorderLayout.CENTER);
            pnlSlot.revalidate();
            pnlSlot.repaint();
            loaded.add(module);
        } catch (RuntimeException failure) {
            JOptionPane.showMessageDialog(this, "Không thể mở màn hình nghiệp vụ.",
                    "Lỗi tải giao diện", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void openFromDashboard(Module module,String context) {
        navigate(module);
        JPanel page=featurePages.get(module);
        if(page instanceof com.quanlynhakhoa.view.kho.KhoPanel inventory)inventory.openOverviewSection(context);
        if(page instanceof com.quanlynhakhoa.view.lichhen.LichHenPanel appointments && !context.isBlank()){
            appointments.openDashboardAppointment(context);
        }
    }

    private void navigate(Module module) {
        if(module==Module.SERVICES)module=Module.SERVICE_CATALOG;
        model.select(module);
        boolean existing=loaded.contains(module);
        loadFeature(module);
        if(existing&&featurePages.get(module) instanceof com.quanlynhakhoa.config.tinhnang.RefreshableFeature page)page.refreshData();
        cards.show(pnlContent, module.name());
        if (btnTongQuan != null) {
            btnTongQuan.setBackground(module == Module.HOME ? new Color(43, 110, 190) : NAVY);
        }
        for (Map.Entry<Module, JMenuItem> entry : links.entrySet()) {
            entry.getValue().setForeground(entry.getKey() == module
                    ? new Color(28, 112, 197) : INK);
            if(entry.getValue().getParent() instanceof javax.swing.JPopupMenu popup&&popup.getInvoker() instanceof JMenu mnuParent)mnuParent.setForeground(Color.WHITE);
        }
        JMenuItem mniSelected=links.get(module);
        if(mniSelected!=null&&mniSelected.getParent() instanceof javax.swing.JPopupMenu popup&&popup.getInvoker() instanceof JMenu mnuParent)mnuParent.setForeground(new Color(160,215,255));
    }

    private void logout() {
        if (!model.isActive()) return;
        model.logout();
        dispose();
        returnToLogin.run();
    }

    public static String labelFor(Module module) {
        return switch (module) {
            case HOME -> "Tổng quan";
            case PATIENTS -> "Khách hàng";
            case MEDICAL_RECORDS -> "Hồ sơ bệnh án";
            case APPOINTMENTS -> "Lịch hẹn";
            case BILLING -> "Hóa đơn";
            case INVENTORY -> "Kho vật tư";
            case WORKFORCE -> "Nhân viên";
            case ACCOUNTS -> "Tài khoản";
            case ROLES -> "Vai trò";
            case AUDIT -> "Nhật ký thao tác";
            case EXAMINATIONS -> "Phiếu khám";
            case TREATMENT_PLANS -> "Kế hoạch điều trị";
            case SERVICE_CATALOG, SERVICES -> "Quản lí dịch vụ";
            case DEBTS -> "Công nợ";
            case PAYMENTS -> "Thanh toán";
            case INVOICE_CANCELLATIONS -> "Duyệt hủy hóa đơn";
            case SUPPLY_REQUESTS -> "Yêu cầu cấp phát";
            case MY_SCHEDULE -> "Lịch làm việc của tôi";
            case EMERGENCY_KIT -> "Kiểm tra hộp cấp cứu";
            case SHIFT_HANDOVERS -> null;
            case STAFF_REVIEWS -> null;
            case REVENUE_REPORTS -> "Thống kê doanh thu";
            case SHIFT_ASSIGNMENTS -> "Phân công ca";
            case RECEPTION -> "Tiếp nhận bệnh nhân";
        };
    }

    private static String roleLabel(DesktopSession session) {
        return switch (session.role()) {
            case SYSTEM_ADMIN -> "Quản trị hệ thống";
            case CLINIC_MANAGER -> "Quản lý phòng khám";
            case RECEPTIONIST -> "Lễ tân";
            case DOCTOR -> "Bác sĩ";
            case NURSE -> "Y tá";
            case INVENTORY_MANAGER -> "Quản lý kho";
        };
    }
}
