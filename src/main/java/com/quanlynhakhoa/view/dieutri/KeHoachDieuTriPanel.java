package com.quanlynhakhoa.view.dieutri;

import com.quanlynhakhoa.controller.dieutri.KeHoachDieuTriController;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.service.lichhen.LichHenService;
import com.quanlynhakhoa.service.dieutri.KeHoachDieuTriService;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

public final class KeHoachDieuTriPanel extends JPanel {
    final JTextField planId=new JTextField(), chartId=new JTextField(), visitId=new JTextField(), planDate=new JTextField(LocalDate.now().toString()), goal=new JTextField();
    final JTextField serviceId=new JTextField(), tooth=new JTextField(), dueDate=new JTextField(LocalDate.now().toString()), stepNote=new JTextField();
    final JButton createPlan=new JButton("Tạo kế hoạch"), addStep=new JButton("Thêm bước điều trị"), completeStep=new JButton("Hoàn thành bước"), cancelStep=new JButton("Hủy bước"), completePlan=new JButton("Hoàn tất kế hoạch"), cancelPlan=new JButton("Hủy kế hoạch"), refresh=new JButton("Làm mới");
    final JButton rescheduleStep = new JButton("Đổi ngày dự kiến"), bookFollowUp = new JButton("Hẹn tái khám");
    private final JButton approve = new JButton("Bệnh nhân đồng ý"), decline = new JButton("Bệnh nhân từ chối");
    private final JButton print = new JButton("Xem phiếu điều trị"), followUp = new JButton("Theo dõi tái khám");
    private final JLabel total = new JLabel("Tổng dự kiến");
    final DefaultTableModel planModel=readonly("Mã KH","Mã hồ sơ","Mã BN","Bệnh nhân","Mã phiếu khám","Ngày lập","Mục tiêu","Trạng thái","Bác sĩ");
    final DefaultTableModel detailModel=readonly("Mã CT","Mã DV","Dịch vụ","Vị trí răng","Ngày dự kiến","Ngày thực hiện","Kết quả","Trạng thái","Nhân viên","Ghi chú","Giá đã chốt (đ)","Giá tham khảo (đ)");
    final JTable plans=new JTable(planModel), details=new JTable(detailModel);

    public KeHoachDieuTriPanel(DesktopSession session){
        setLayout(new BorderLayout(8,8)); JPanel create=new JPanel(new GridLayout(0,4,7,7));
        JLabel title = new JLabel("Kế hoạch điều trị");
        title.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 23));
        add(title, BorderLayout.NORTH);
        field(create,"Mã kế hoạch (≤10)",planId);
        field(create,"Mã hồ sơ bệnh án",chartId);
        field(create,"Mã phiếu khám (tùy chọn)",visitId);
        field(create,"Ngày lập yyyy-MM-dd",com.quanlynhakhoa.view.hethong.DateInput.iso(planDate,"ngày lập kế hoạch"));
        field(create,"Mục tiêu",goal);create.add(createPlan);create.add(refresh);
        JPanel step=new JPanel(new GridLayout(0,4,7,7));
        field(step,"Mã kế hoạch đang chọn",new JLabel("Chọn ở bảng trên"));
        field(step,"Mã dịch vụ",serviceId);
        field(step,"Vị trí răng",tooth);
        field(step,"Ngày dự kiến yyyy-MM-dd",com.quanlynhakhoa.view.hethong.DateInput.iso(dueDate,"ngày dự kiến điều trị"));
        field(step,"Ghi chú",stepNote);
        step.add(addStep);
        step.add(completeStep);
        step.add(cancelStep);
        step.add(rescheduleStep);
        step.add(bookFollowUp);
        step.add(completePlan);
        step.add(cancelPlan);
        step.add(approve);
        step.add(decline);
        step.add(print);
        step.add(followUp);
        JPanel top=new JPanel(new BorderLayout(5,5));
        top.add(create,BorderLayout.NORTH);
        top.add(new JScrollPane(plans),BorderLayout.CENTER);
        JPanel bottom=new JPanel(new BorderLayout(5,5));

        bottom.add(total, BorderLayout.NORTH);
        bottom.add(new JScrollPane(details),BorderLayout.CENTER);
        plans.getColumnModel().getColumn(7).setCellRenderer(statusRenderer());
        details.getColumnModel().getColumn(7).setCellRenderer(statusRenderer());
        detailModel.addTableModelListener(e -> total.setText(PhieuDieuTri.tongGia(detailModel)));
        bottom.add(step,BorderLayout.SOUTH);
        JSplitPane split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,top,bottom);
        split.setResizeWeight(.48);
        add(split,BorderLayout.CENTER);
        plans.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        details.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        new KeHoachDieuTriController(this, new KeHoachDieuTriService(session), new LichHenService(session));
    }

    public JButton approve() { return approve; }
    public JButton decline() { return decline; }
    public JButton printPlan() { return print; }
    public JButton followUp() { return followUp; }

    public void hienPhieu() {
        int row = plans.getSelectedRow();
        if (row >= 0) PhieuDieuTri.hien(this, planModel, plans.convertRowIndexToModel(row), detailModel);
    }

    private static javax.swing.table.DefaultTableCellRenderer statusRenderer() {
        return new javax.swing.table.DefaultTableCellRenderer() {
            @Override protected void setValue(Object value) {
                super.setValue(nhanTrangThai(value));
            }
        };
    }

    static String nhanTrangThai(Object value) {
        if (value == null) return "";
        return switch (value.toString()) {
            case "CHO_DONG_Y" -> "Chờ đồng ý";
            case "DANG_THUC_HIEN" -> "Đang điều trị";
            case "CHUA_THUC_HIEN" -> "Chưa thực hiện";
            case "DA_THUC_HIEN" -> "Đã thực hiện";
            case "HOAN_THANH" -> "Hoàn thành";
            case "DA_HUY" -> "Đã hủy";
            case "TU_CHOI" -> "Từ chối";
            default -> value.toString();
        };
    }

    public String selectedPlanStatus() {
        int row = plans.getSelectedRow();
        return row < 0 ? "" : String.valueOf(planModel.getValueAt(plans.convertRowIndexToModel(row), 7));
    }

    public String selectedDetailStatus() {
        int row = details.getSelectedRow();
        return row < 0 ? "" : String.valueOf(detailModel.getValueAt(details.convertRowIndexToModel(row), 7));
    }

    public void selectPlan(String planId) {
        if (planId == null) return;
        for (int row = 0; row < planModel.getRowCount(); row++) {
            if (planId.equals(planModel.getValueAt(row, 0))) {
                int viewRow = plans.convertRowIndexToView(row);
                plans.setRowSelectionInterval(viewRow, viewRow);
                return;
            }
        }
    }

    private static void field(JPanel panel,String label,java.awt.Component input){
        panel.add(new JLabel(label));
        panel.add(input);
    }

    private static DefaultTableModel readonly(String... names){
        return new DefaultTableModel(names,0){
            @Override public boolean isCellEditable(int r,int c){
                return false;
            }
        };
    }
    public String selectedPlan(){
        int r=plans.getSelectedRow();
        return r<0?null:String.valueOf(planModel.getValueAt(plans.convertRowIndexToModel(r),0));
    }
    public Integer selectedDetail(){
        int r=details.getSelectedRow();
        if(r<0)return null;
        return Integer.valueOf(String.valueOf(detailModel.getValueAt(details.convertRowIndexToModel(r),0)));
    }

    // Controller bindings; widgets remain owned by this view.
    public JButton addStep() { return addStep; }
    public JButton cancelPlan() { return cancelPlan; }
    public JButton cancelStep() { return cancelStep; }
    public JTextField chartId() { return chartId; }
    public JButton completePlan() { return completePlan; }
    public JButton completeStep() { return completeStep; }
    public JButton createPlan() { return createPlan; }
    public DefaultTableModel detailModel() { return detailModel; }
    public JTextField dueDate() { return dueDate; }
    public JTextField goal() { return goal; }
    public JTextField planDate() { return planDate; }
    public JTextField planId() { return planId; }
    public DefaultTableModel planModel() { return planModel; }
    public JTable plans() { return plans; }
    public JTable details() { return details; }
    public JButton rescheduleStep() { return rescheduleStep; }
    public JButton bookFollowUp() { return bookFollowUp; }
    public JButton refresh() { return refresh; }
    public JTextField serviceId() { return serviceId; }
    public JTextField stepNote() { return stepNote; }
    public JTextField tooth() { return tooth; }
    public JTextField visitId() { return visitId; }
}
