package com.quanlynhakhoa.view.vaitro;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.config.tinhnang.RefreshableFeature;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import com.quanlynhakhoa.model.vaitro.TongQuanVaiTro;
import com.quanlynhakhoa.service.vaitro.TongQuanVaiTroService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.enums.Quyen;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/** Read-only role catalog and permission matrix. No role editing or SQL writes. */
public final class VaiTroPanel extends JPanel implements RefreshableFeature {
    private static final Color NAVY = new Color(29, 61, 102);
    private static final Color MUTED = new Color(99, 115, 134);
    private static final Color BORDER = new Color(220, 231, 242);
    private final DesktopSession session;
    private final TongQuanVaiTroService service;
    private final JComboBox<VaiTroHeThong> chonVaiTro = new JComboBox<>(VaiTroHeThong.values());
    private final JButton btnLamMoi = new JButton("Làm mới");
    private final JLabel trangThai = new JLabel("Chưa tải dữ liệu");
    private final JLabel tieuDeVaiTro = new JLabel("Vai trò");
    private final JLabel moTaVaiTro = new JLabel("—");
    private final JLabel thongKeVaiTro = new JLabel("—");
    private final JTextArea danhSachQuyenDaCap = new JTextArea(8, 20);
    private final PermissionMatrixModel matrix = new PermissionMatrixModel();
    private final JTable table = new JTable(matrix);
    private List<TongQuanVaiTro> duLieu = List.of();
    private boolean loading;
    private boolean reloadPending;

    public VaiTroPanel(DesktopSession session) {
        this(session, new TongQuanVaiTroService(session, TeamDevConnection::open), true);
    }

    VaiTroPanel(DesktopSession session, TongQuanVaiTroService service, boolean autoLoad) {
        this.session = Objects.requireNonNull(session, "session");
        this.service = Objects.requireNonNull(service, "service");
        setLayout(new BorderLayout(0, 16));
        setBackground(new Color(245, 248, 252));
        setBorder(new EmptyBorder(24, 26, 24, 26));

        JPanel heading = new JPanel(new BorderLayout(0, 6));
        heading.setOpaque(false);
        JLabel title = new JLabel("Vai trò và phân quyền");
        title.setFont(new Font("SansSerif", Font.BOLD, 23));
        title.setForeground(NAVY);
        heading.add(title, BorderLayout.NORTH);
        add(heading, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 9));
        toolbar.setBackground(Color.WHITE);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(5, 9, 5, 9)));
        toolbar.add(new JLabel("Chọn vai trò:"));
        chonVaiTro.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                setText(value instanceof VaiTroHeThong role ? roleText(role) : "—");
                return this;
            }
        });
        toolbar.add(chonVaiTro);
        toolbar.add(btnLamMoi);
        body.add(toolbar, BorderLayout.NORTH);

        JPanel details = new JPanel(new BorderLayout(0, 10));
        details.setBackground(Color.WHITE);
        details.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), new EmptyBorder(16, 18, 15, 18)));
        tieuDeVaiTro.setFont(new Font("SansSerif", Font.BOLD, 18));
        tieuDeVaiTro.setForeground(NAVY);
        moTaVaiTro.setForeground(MUTED);
        JPanel identity = new JPanel(new GridLayout(0, 1, 0, 7));
        identity.setOpaque(false);
        identity.add(tieuDeVaiTro);
        identity.add(moTaVaiTro);
        identity.add(thongKeVaiTro);
        details.add(identity, BorderLayout.NORTH);
        danhSachQuyenDaCap.setEditable(false);
        danhSachQuyenDaCap.setBackground(Color.WHITE);
        danhSachQuyenDaCap.setLineWrap(true);
        danhSachQuyenDaCap.setWrapStyleWord(true);
        danhSachQuyenDaCap.setFont(new Font("SansSerif", Font.PLAIN, 13));
        details.add(new JScrollPane(danhSachQuyenDaCap), BorderLayout.CENTER);
        details.setPreferredSize(new java.awt.Dimension(100, 225));
        body.add(details, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 7));
        bottom.setOpaque(false);
        JLabel matrixHeading = new JLabel("Ma trận quyền thực tế (" + Quyen.values().length + " quyền × " + VaiTroHeThong.values().length + " vai trò)");
        matrixHeading.setForeground(NAVY);
        matrixHeading.setFont(new Font("SansSerif", Font.BOLD, 15));
        bottom.add(matrixHeading, BorderLayout.NORTH);
        table.setRowHeight(26);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(250);
        for (int i = 1; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(155);
            table.getColumnModel().getColumn(i).setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable t, Object value,
                        boolean selected, boolean focused, int row, int column) {
                    super.getTableCellRendererComponent(t,
                            Boolean.TRUE.equals(value) ? "✓" : "—", selected, focused, row, column);
                    setHorizontalAlignment(CENTER);
                    return this;
                }
            });
        }
        JScrollPane scroller = new JScrollPane(table);
        scroller.setBorder(BorderFactory.createLineBorder(BORDER));
        scroller.setPreferredSize(new java.awt.Dimension(100, 258));
        bottom.add(scroller, BorderLayout.CENTER);
        trangThai.setForeground(MUTED);
        bottom.add(trangThai, BorderLayout.SOUTH);
        body.add(bottom, BorderLayout.SOUTH);
        javax.swing.JTabbedPane roleTabs = new javax.swing.JTabbedPane();
        roleTabs.addTab("Ma trận quyền hiện tại", body);
        roleTabs.addTab("Quản lý quyền (MVP)", new PhanQuyenCoBanPanel(session));
        add(roleTabs, BorderLayout.CENTER);

        chonVaiTro.addActionListener(e -> showRole());
        btnLamMoi.addActionListener(e -> reload());
        setControls();
        if (autoLoad) reload();
    }

    @Override public void refreshData() {
        if (SwingUtilities.isEventDispatchThread()) reload();
        else SwingUtilities.invokeLater(this::reload);
    }

    private void reload() {
        if (!session.isActive()) {
            duLieu = List.of();
            matrix.setRows(duLieu);
            clearDetails();
            trangThai.setText("Phiên đăng nhập đã kết thúc.");
            setControls();
            return;
        }
        if (loading) {
            reloadPending = true;
            return;
        }
        loading = true;
        setControls();
        trangThai.setText("Đang tải số tài khoản theo vai trò...");
        new SwingWorker<List<TongQuanVaiTro>, Void>() {
            @Override protected List<TongQuanVaiTro> doInBackground() throws Exception {
                return service.load();
            }
            @Override protected void done() {
                loading = false;
                if (!session.isActive()) {
                    reloadPending = false;
                    duLieu = List.of();
                    matrix.setRows(duLieu);
                    clearDetails();
                    trangThai.setText("Phiên đăng nhập đã kết thúc.");
                    setControls();
                    return;
                }
                try {
                    List<TongQuanVaiTro> result = get();
                    if (!reloadPending) {
                        duLieu = result;
                        matrix.setRows(result);
                        showRole();
                        int total = result.stream().mapToInt(TongQuanVaiTro::accountCount).sum();
                        trangThai.setText(result.size() + " vai trò · " + total
                                + " tài khoản (mọi trạng thái)");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    if (!reloadPending) showLoadFailure();
                } catch (ExecutionException | CancellationException failure) {
                    if (!reloadPending) showLoadFailure();
                } finally {
                    if (reloadPending) {
                        reloadPending = false;
                        reload();
                    } else {
                        setControls();
                    }
                }
            }
        }.execute();
    }

    private void showLoadFailure() {
        duLieu = List.of();
        matrix.setRows(duLieu);
        clearDetails();
        trangThai.setText("Không thể tải vai trò. Kiểm tra kết nối SQL và quyền đọc tài khoản.");
    }

    private void clearDetails() {
        tieuDeVaiTro.setText("Vai trò");
        moTaVaiTro.setText("—");
        thongKeVaiTro.setText("—");
        danhSachQuyenDaCap.setText("");
    }

    private void showRole() {
        VaiTroHeThong selected = (VaiTroHeThong) chonVaiTro.getSelectedItem();
        TongQuanVaiTro overview = duLieu.stream()
                .filter(row -> row.role() == selected).findFirst().orElse(null);
        if (overview == null) {
            clearDetails();
            return;
        }
        tieuDeVaiTro.setText(roleText(overview.role()));
        moTaVaiTro.setText(roleDescription(overview.role()));
        thongKeVaiTro.setText(overview.accountCount() + " tài khoản · "
                + overview.permissions().size() + " / " + Quyen.values().length + " quyền");
        StringBuilder granted = new StringBuilder("Các quyền đang được cấp:\n");
        for (Quyen permission : Quyen.values()) {
            if (overview.permissions().contains(permission)) {
                granted.append("• ").append(permissionText(permission)).append('\n');
            }
        }
        danhSachQuyenDaCap.setText(granted.toString());
        danhSachQuyenDaCap.setCaretPosition(0);
    }

    private void setControls() {
        btnLamMoi.setEnabled(session.isActive() && !loading);
        chonVaiTro.setEnabled(session.isActive() && !loading && !duLieu.isEmpty());
    }

    private static String roleText(VaiTroHeThong role) {
        return switch (role) {
            case RECEPTIONIST -> "Lễ tân";
            case DOCTOR -> "Bác sĩ";
            case NURSE -> "Y tá";
            case CLINIC_MANAGER -> "Quản lý phòng khám";
            case INVENTORY_MANAGER -> "Quản lý kho";
            case SYSTEM_ADMIN -> "Quản trị hệ thống";
        };
    }

    private static String roleDescription(VaiTroHeThong role) {
        return switch (role) {
            case RECEPTIONIST -> "Tiếp nhận, lịch hẹn và nghiệp vụ lễ tân";
            case DOCTOR -> "Hồ sơ bệnh án và nghiệp vụ chuyên môn";
            case NURSE -> "Hỗ trợ điều trị và dụng cụ cấp cứu";
            case CLINIC_MANAGER -> "Điều hành nhân sự, tài khoản và hoạt động phòng khám";
            case INVENTORY_MANAGER -> "Quản lý thuốc, vật tư và kho";
            case SYSTEM_ADMIN -> "Quản trị toàn bộ ứng dụng; cấp bằng cơ chế riêng";
        };
    }

    private static String permissionText(Quyen permission) {
        return switch (permission) {
            case PATIENT_READ -> "Xem bệnh nhân";
            case PATIENT_CREATE -> "Tạo bệnh nhân";
            case PATIENT_UPDATE -> "Cập nhật bệnh nhân";
            case MEDICAL_RECORD_READ -> "Xem hồ sơ bệnh án";
            case MEDICAL_RECORD_UPDATE -> "Cập nhật hồ sơ bệnh án";
            case APPOINTMENT_READ -> "Xem lịch hẹn";
            case APPOINTMENT_MANAGE -> "Quản lý lịch hẹn";
            case BILLING_READ -> "Xem hóa đơn";
            case BILLING_MANAGE -> "Quản lý hóa đơn";
            case INVENTORY_READ -> "Xem kho";
            case INVENTORY_MANAGE -> "Quản lý kho";
            case WORKFORCE_READ -> "Xem nhân viên";
            case WORKFORCE_MANAGE -> "Quản lý nhân viên";
            case ACCOUNT_MANAGE -> "Quản lý tài khoản";
            case ROLE_MANAGE -> "Xem và quản lý chính sách vai trò";
            case AUDIT_READ -> "Xem nhật ký thao tác";
            case PATIENT_CHECK_IN -> "Tiếp đón bệnh nhân";
            case REEXAM_SCHEDULE -> "Đặt lịch tái khám";
            case SUPPLY_REQUEST -> "Yêu cầu cấp phát";
            case EMERGENCY_KIT_CHECK -> "Kiểm tra hộp cấp cứu";
            case SCHEDULE_SELF_READ -> "Xem lịch làm việc cá nhân";
            case SERVICE_CATALOG_MANAGE -> "Quản lý danh mục dịch vụ";
            case INVOICE_CANCEL_REQUEST -> "Yêu cầu hủy hóa đơn";
            case INVOICE_CANCEL_APPROVE -> "Duyệt hủy hóa đơn";
            case REVENUE_REPORT_READ -> "Xem thống kê doanh thu";
            case SHIFT_HANDOVER_MANAGE -> "Bàn giao ca theo phân công";
            case STAFF_REVIEW_SELF_READ -> "Xem đánh giá của tôi";
        };
    }

    private static final class PermissionMatrixModel extends AbstractTableModel {
        private static final VaiTroHeThong[] ROLES = VaiTroHeThong.values();
        private List<TongQuanVaiTro> danhSach = List.of();
        void setRows(List<TongQuanVaiTro> values) {
            danhSach = List.copyOf(values);
            fireTableDataChanged();
        }
        @Override public int getRowCount() {
            return danhSach.isEmpty() ? 0 : Quyen.values().length;
        }
        @Override public int getColumnCount() { return ROLES.length + 1; }
        @Override public String getColumnName(int index) {
            return index == 0 ? "Quyền nghiệp vụ" : roleText(ROLES[index - 1]);
        }
        @Override public Object getValueAt(int row, int column) {
            Quyen permission = Quyen.values()[row];
            if (column == 0) return permissionText(permission);
            VaiTroHeThong role = ROLES[column - 1];
            return danhSach.stream().filter(item -> item.role() == role).findFirst()
                    .map(item -> item.permissions().contains(permission)).orElse(false);
        }
        @Override public Class<?> getColumnClass(int column) {
            return column == 0 ? String.class : Boolean.class;
        }
        @Override public boolean isCellEditable(int row, int column) { return false; }
    }
}
