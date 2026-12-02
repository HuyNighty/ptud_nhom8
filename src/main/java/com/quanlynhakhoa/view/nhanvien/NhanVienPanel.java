package com.quanlynhakhoa.view.nhanvien;

import com.quanlynhakhoa.model.nhanvien.KetQuaDanhSachNhanVien;
import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.config.tinhnang.RefreshableFeature;
import com.quanlynhakhoa.enums.TrangThaiNhanVien;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.model.nhanvien.DongDanhSachNhanVien;
import com.quanlynhakhoa.service.nhanvien.DanhSachNhanVienService;
import com.quanlynhakhoa.service.nhanvien.TaoNhanVienService;
import com.quanlynhakhoa.service.nhansu.HoSoNhanVienService;
import com.quanlynhakhoa.model.nhanvien.YeuCauTaoNhanVien;
import com.quanlynhakhoa.model.nhanvien.NhanChucDanh;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;

/** Workforce directory and scoped staff creation; account creation remains separate. */
public final class NhanVienPanel extends JPanel implements RefreshableFeature {
    private static final Color NAVY = new Color(29, 61, 102);
    private static final Color MUTED = new Color(99, 115, 134);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DesktopSession session;
    private final DanhSachNhanVienService service;
    private final TaoNhanVienService boTao;
    private final HoSoNhanVienService hoSo;
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());
    private final JTextField txtTuKhoa = new JTextField(20);
    private final JComboBox<TrangThaiNhanVien> cmbStatus = new JComboBox<>();
    private final JButton btnTimKiem = new JButton("Tìm kiếm");
    private final JButton btnLamMoi = new JButton("Làm mới");
    private final JButton btnTao = new JButton("Thêm nhân viên");
    private final JButton btnSua = new JButton("Sửa hồ sơ");
    private final JButton btnNghiViec = new JButton("Nghỉ việc");
    private final JLabel lblTrangThai = new JLabel("Chưa tải dữ liệu");
    private final JLabel lblChiTiet = new JLabel("Chọn một nhân viên để xem thông tin.");
    private final EmployeeTableModel tableModel = new EmployeeTableModel();
    private final JTable table = new JTable(tableModel);
    private boolean loading;
    private boolean creating;
    private boolean reloadPending;

    public NhanVienPanel(DesktopSession session) {
        this(session, new DanhSachNhanVienService(session, TeamDevConnection::open), true);
    }

    NhanVienPanel(DesktopSession session, DanhSachNhanVienService service, boolean autoLoad) {
        this.session = Objects.requireNonNull(session, "session");
        this.service = Objects.requireNonNull(service, "service");
        this.boTao = new TaoNhanVienService(session, TeamDevConnection::open);
        this.hoSo = new HoSoNhanVienService(session, TeamDevConnection::open);
        setLayout(new BorderLayout(0, 16));
        setBackground(new Color(245, 248, 252));
        setBorder(new EmptyBorder(24, 26, 24, 26));

        JPanel heading = new JPanel(new BorderLayout(0, 7));
        heading.setOpaque(false);
        JLabel title = new JLabel("Danh sách nhân viên");
        title.setFont(new Font("SansSerif", Font.BOLD, 23));
        title.setForeground(NAVY);
        heading.add(title, BorderLayout.NORTH);
        add(heading, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 8));
        filters.setBackground(Color.WHITE);
        filters.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 231, 242)),
                new EmptyBorder(7, 10, 7, 10)));
        filters.add(new JLabel("Mã / tên nhân viên:"));
        filters.add(txtTuKhoa);
        cmbStatus.addItem(null);
        for (TrangThaiNhanVien status : TrangThaiNhanVien.values()) cmbStatus.addItem(status);
        cmbStatus.setRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(
                    javax.swing.JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                setText(value == null ? "Tất cả trạng thái" : statusText((TrangThaiNhanVien) value));
                return this;
            }
        });
        filters.add(cmbStatus);
        filters.add(btnTimKiem);
        filters.add(btnLamMoi);
        filters.add(btnTao);
        filters.add(btnSua);
        filters.add(btnNghiViec);
        body.add(filters, BorderLayout.NORTH);

        table.setRowHeight(30);
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelected();
                updateControls();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(220, 231, 242)));
        body.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(0, 7));
        footer.setOpaque(false);
        lblChiTiet.setForeground(NAVY);
        lblTrangThai.setForeground(MUTED);
        footer.add(lblChiTiet, BorderLayout.NORTH);
        footer.add(lblTrangThai, BorderLayout.SOUTH);
        body.add(footer, BorderLayout.SOUTH);
        add(body, BorderLayout.CENTER);

        btnTao.addActionListener(event -> employeeForm(null));
        btnSua.addActionListener(event -> editEmployee());
        btnNghiViec.addActionListener(event -> departEmployee());
        btnTimKiem.addActionListener(event -> load());
        btnLamMoi.addActionListener(event -> { txtTuKhoa.setText(""); cmbStatus.setSelectedIndex(0); load(); });
        txtTuKhoa.addActionListener(event -> load());
        cmbStatus.addActionListener(event -> load());
        updateControls();
        if (autoLoad) load();
    }

    @Override public void refreshData() {
        if (SwingUtilities.isEventDispatchThread()) {
            load();
        } else {
            SwingUtilities.invokeLater(this::load);
        }
    }

    private void load() {
        if (!session.isActive()) {
            tableModel.setRows(List.of());
            lblTrangThai.setText("Phiên đăng nhập đã kết thúc.");
            updateControls();
            return;
        }
        if (loading || creating) {
            reloadPending = true;
            return;
        }
        String keyword = txtTuKhoa.getText().trim();
        if (keyword.length() > 80) {
            lblTrangThai.setText("Từ khóa tìm kiếm tối đa 80 ký tự.");
            return;
        }
        TrangThaiNhanVien status = (TrangThaiNhanVien) cmbStatus.getSelectedItem();
        loading = true;
        updateControls();
        lblTrangThai.setText("Đang tải nhân viên...");
        new SwingWorker<KetQuaDanhSachNhanVien, Void>() {
            @Override protected KetQuaDanhSachNhanVien doInBackground() throws Exception {
                return service.search(keyword, status);
            }
            @Override protected void done() {
                loading = false;
                if (!session.isActive()) {
                    reloadPending = false;
                    tableModel.setRows(List.of());
                    lblTrangThai.setText("Phiên đăng nhập đã kết thúc.");
                    updateControls();
                    return;
                }
                try {
                    KetQuaDanhSachNhanVien result = get();
                    if (!reloadPending) {
                        tableModel.setRows(result.rows());
                        lblChiTiet.setText("Chọn một nhân viên để xem thông tin.");
                        lblTrangThai.setText(result.rows().size() + " nhân viên"
                                + (result.truncated() ? " (giới hạn 200, hãy lọc thêm)" : ""));
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    if (!reloadPending) lblTrangThai.setText("Tải dữ liệu bị gián đoạn.");
                } catch (ExecutionException | CancellationException failure) {
                    if (!reloadPending) {
                        tableModel.setRows(List.of());
                        lblChiTiet.setText("Không có dữ liệu hiển thị.");
                        lblTrangThai.setText("Không thể tải nhân viên. Kiểm tra kết nối hoặc liên hệ quản trị viên.");
                    }
                } finally {
                    if (reloadPending) {
                        reloadPending = false;
                        load();
                    } else {
                        updateControls();
                    }
                }
            }
        }.execute();
    }

    private void updateControls() {
        boolean ready = session.isActive() && !loading && !creating;
        btnTimKiem.setEnabled(ready);
        btnLamMoi.setEnabled(ready);
        txtTuKhoa.setEnabled(ready);
        cmbStatus.setEnabled(ready);
        boolean manage = ready && authorization.can(session, Quyen.WORKFORCE_MANAGE);
        var selected = selectedEmployee();
        btnTao.setEnabled(manage);
        btnSua.setEnabled(manage && selected != null);
        btnNghiViec.setEnabled(manage && selected != null && selected.status() == TrangThaiNhanVien.DANG_LAM_VIEC
                && selected.accountRole() != VaiTroHeThong.SYSTEM_ADMIN && !session.accountId().equals(selected.accountId()));
    }

    private void editEmployee() {
        var selected = selectedEmployee();
        if (!btnSua.isEnabled() || selected == null) return;
        creating = true;
        updateControls();
        lblTrangThai.setText("Đang tải hồ sơ…");
        new SwingWorker<YeuCauTaoNhanVien, Void>() {
            @Override protected YeuCauTaoNhanVien doInBackground() throws Exception {
                return hoSo.profile(selected.employeeId());
            }

            @Override protected void done() {
                creating = false;
                updateControls();
                try {
                    var row = get();
                    if (session.isActive()) {
                        lblTrangThai.setText("Hồ sơ " + row.employeeId());
                        employeeForm(row);
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    lblTrangThai.setText("Tải hồ sơ bị gián đoạn.");
                } catch (ExecutionException | CancellationException failure) {
                    showWriteError(failure, "Không thể tải hồ sơ nhân viên.");
                } finally {
                    if (reloadPending && !creating) {
                        reloadPending = false;
                        load();
                    }
                }
            }
        }.execute();
    }

    private void departEmployee() {
        var selected = selectedEmployee();
        if (!btnNghiViec.isEnabled() || selected == null) return;
        JTextField reason = new JTextField(28);
        JPanel form = new JPanel(new BorderLayout(0, 8));
        form.add(new JLabel("Lý do nghỉ việc của " + selected.fullName()), BorderLayout.NORTH);
        form.add(reason, BorderLayout.CENTER);
        form.add(new JLabel("Tài khoản liên kết sẽ bị vô hiệu hóa."), BorderLayout.SOUTH);
        if (JOptionPane.showConfirmDialog(this, form, "Xác nhận nghỉ việc",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        String note = reason.getText();
        saveEmployee("Đang xử lý nghỉ việc…", "Đã hoàn tất nghỉ việc", () -> {
            hoSo.depart(selected.employeeId(), note);
            return "Đã ghi nhận nghỉ việc cho " + selected.fullName() + ".";
        });
    }

    private void employeeForm(YeuCauTaoNhanVien existing) {
        if (!session.isActive() || loading || creating ||
                !authorization.can(session, Quyen.WORKFORCE_MANAGE)) return;

        JTextField txtId = new JTextField(16);
        JTextField txtName = new JTextField(24);
        JTextField txtPhone = new JTextField(16);
        JComboBox<String> cmbJob = createJobPicker();
        JTextField txtBirth = new JTextField(10);
        JComboBox<String> cmbGender = new JComboBox<>(new String[] {"", "NAM", "NU", "KHAC"});
        JTextField txtEmail = new JTextField(24);
        JTextField txtJoined = new JTextField(LocalDate.now().toString(), 10);
        JTextField txtSpecialty = new JTextField(24);
        boolean editing = existing != null;
        if (editing) {
            txtId.setText(existing.employeeId());
            txtId.setEditable(false);
            txtName.setText(existing.fullName());
            txtPhone.setText(existing.phone());
            cmbJob.addItem(existing.jobTitle());
            cmbJob.setSelectedItem(existing.jobTitle());
            cmbJob.setEnabled(false);
            txtBirth.setText(Objects.toString(existing.birthDate(), ""));
            cmbGender.setSelectedItem(Objects.toString(existing.gender(), ""));
            txtEmail.setText(existing.email());
            txtJoined.setText(Objects.toString(existing.joinedAt(), ""));
            txtSpecialty.setText(existing.specialty());
        }

        JPanel form = new JPanel(new GridLayout(0, 2, 10, 9));
        form.add(new JLabel("Mã nhân viên (*):")); form.add(txtId);
        form.add(new JLabel("Họ tên (*):")); form.add(txtName);
        form.add(new JLabel("Số điện thoại (*):")); form.add(txtPhone);
        form.add(new JLabel("Chức danh (*):")); form.add(cmbJob);
        form.add(new JLabel("Ngày sinh (yyyy-MM-dd):")); form.add(com.quanlynhakhoa.view.hethong.DateInput.wrap(txtBirth,"ngày sinh",java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,LocalDate.now().minusYears(120),LocalDate.now()));
        form.add(new JLabel("Giới tính:")); form.add(cmbGender);
        form.add(new JLabel("Email:")); form.add(txtEmail);
        form.add(new JLabel("Ngày vào làm (yyyy-MM-dd):")); form.add(editing ? new JLabel(txtJoined.getText())
                : com.quanlynhakhoa.view.hethong.DateInput.iso(txtJoined,"ngày vào làm"));
        form.add(new JLabel("Chuyên môn:")); form.add(txtSpecialty);

        int choice = JOptionPane.showConfirmDialog(this, form,
                editing ? "Sửa hồ sơ nhân viên" : "Thêm nhân viên (chưa cấp tài khoản)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        final YeuCauTaoNhanVien request;
        try {
            var input = new YeuCauTaoNhanVien(
                    txtId.getText(), txtName.getText(), txtPhone.getText(),
                    (String) cmbJob.getSelectedItem(), parseOptionalDate(txtBirth.getText()),
                    (String) cmbGender.getSelectedItem(), txtEmail.getText(),
                    parseOptionalDate(txtJoined.getText()), txtSpecialty.getText());
            request = editing ? TaoNhanVienService.validateEdit(input) : TaoNhanVienService.validate(input);
        } catch (IllegalArgumentException error) {
            JOptionPane.showMessageDialog(this, error.getMessage(),
                    "Dữ liệu nhân viên chưa hợp lệ", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (editing) {
            saveEmployee("Đang lưu hồ sơ…", "Đã cập nhật hồ sơ", () -> {
                hoSo.update(request, existing);
                return "Đã cập nhật hồ sơ " + existing.employeeId() + ".";
            });
        } else {
            saveEmployee("Đang tạo nhân viên...", "Tạo nhân viên thành công", () ->
                    "Đã tạo nhân viên " + boTao.create(request)
                    + ".\nChuyển sang Tài khoản để cấp tài khoản cho nhân viên này.");
        }
    }

    private void saveEmployee(String progress, String successTitle, java.util.concurrent.Callable<String> task) {
        creating = true;
        updateControls();
        lblTrangThai.setText(progress);
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception { return task.call(); }

            @Override protected void done() {
                creating = false;
                updateControls();
                if (!session.isActive()) {
                    reloadPending = false;
                    load();
                    return;
                }
                try {
                    String message = get();
                    JOptionPane.showMessageDialog(NhanVienPanel.this, message, successTitle, JOptionPane.INFORMATION_MESSAGE);
                    reloadPending = false;
                    load();
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    lblTrangThai.setText("Thao tác bị gián đoạn. Hãy làm mới để xác minh.");
                } catch (ExecutionException | CancellationException failure) {
                    showWriteError(failure, "Không thể lưu nhân viên. Kiểm tra kết nối hoặc quyền SQL và tải lại.");
                } finally {
                    if (reloadPending && session.isActive()) {
                        reloadPending = false;
                        load();
                    }
                }
            }
        }.execute();
    }

    private void showWriteError(Exception failure, String fallback) {
        Throwable cause = failure.getCause();
        String message = cause instanceof IllegalArgumentException ? cause.getMessage() : fallback;
        lblTrangThai.setText(message);
        JOptionPane.showMessageDialog(this, message, "Thao tác nhân viên thất bại", JOptionPane.WARNING_MESSAGE);
    }

    private static LocalDate parseOptionalDate(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException failure) {
            throw new IllegalArgumentException("Ngày tháng phải có dạng yyyy-MM-dd.");
        }
    }

    private DongDanhSachNhanVien selectedEmployee() {
        int viewIndex = table.getSelectedRow();
        return viewIndex < 0 || viewIndex >= table.getRowCount() ? null
                : tableModel.rowAt(table.convertRowIndexToModel(viewIndex));
    }

    private void showSelected() {
        var row = selectedEmployee();
        if (row == null) return;
        lblChiTiet.setText("Nhân viên " + row.employeeId() + " · " + row.fullName()
                + " · " + (row.hasAccount() ? "Tài khoản " + row.accountId() : "Chưa có tài khoản"));
    }

    private static String jobText(String job) {
        return NhanChucDanh.label(job);
    }

    static JComboBox<String> createJobPicker() {
        JComboBox<String> picker = new JComboBox<>(new String[] {"LT", "BS", "YT", "QL", "KHO"});
        picker.setRenderer(new DefaultListCellRenderer() {
            @Override public java.awt.Component getListCellRendererComponent(
                    javax.swing.JList<?> list, Object value, int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                setText(NhanChucDanh.label((String) value));
                return this;
            }
        });
        return picker;
    }

    private static String statusText(TrangThaiNhanVien status) {
        return status == TrangThaiNhanVien.DANG_LAM_VIEC ? "Đang làm việc" : "Nghỉ việc";
    }

    private static String roleText(VaiTroHeThong role) {
        if (role == null) return "—";
        return switch (role) {
            case SYSTEM_ADMIN -> "Quản trị hệ thống";
            case RECEPTIONIST -> "Lễ tân";
            case DOCTOR -> "Bác sĩ";
            case NURSE -> "Y tá";
            case CLINIC_MANAGER -> "Quản lý phòng khám";
            case INVENTORY_MANAGER -> "Quản lý kho";
        };
    }

    private static final class EmployeeTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {
                "Mã NV", "Họ tên", "Chức danh", "Trạng thái", "Ngày vào làm", "Tài khoản", "Vai trò"
        };
        private List<DongDanhSachNhanVien> danhSach = new ArrayList<>();

        void setRows(List<DongDanhSachNhanVien> values) {
            danhSach = List.copyOf(values);
            fireTableDataChanged();
        }

        DongDanhSachNhanVien rowAt(int index) {
            return danhSach.get(index);
        }

        @Override public int getRowCount() { return danhSach.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }
        @Override public Object getValueAt(int rowIndex, int columnIndex) {
            DongDanhSachNhanVien row = danhSach.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> row.employeeId();
                case 1 -> row.fullName();
                case 2 -> jobText(row.jobTitle());
                case 3 -> statusText(row.status());
                case 4 -> row.joinedAt() == null ? "—" : DATE.format(row.joinedAt());
                case 5 -> row.hasAccount() ? row.accountId() : "Chưa có";
                case 6 -> roleText(row.accountRole());
                default -> "";
            };
        }
    }
}
