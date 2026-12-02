package com.quanlynhakhoa.controller.dieutri;

import com.quanlynhakhoa.view.dieutri.KeHoachDieuTriPanel;
import com.quanlynhakhoa.service.dieutri.KeHoachDieuTriService;
import com.quanlynhakhoa.service.dieutri.KeHoachDieuTriKhongKhaDungException;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.entity.LichHen;
import com.quanlynhakhoa.service.lichhen.LichHenService;
import com.quanlynhakhoa.service.benhnhan.DuLieuDaThayDoiException;
import com.quanlynhakhoa.model.dieutri.KeHoachDieuTriDaThayDoiException;
import com.quanlynhakhoa.view.lichhen.TheoDoiTaiKhamDialog;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

public final class KeHoachDieuTriController {
    private final KeHoachDieuTriPanel view;
    private final KeHoachDieuTriService service;
    private final LichHenService appointments;
    private int activeTasks;
    private int detailRequest;
    private String loadedPlan;

    public KeHoachDieuTriController(KeHoachDieuTriPanel view, KeHoachDieuTriService service,
                                    LichHenService appointments) {
        this.view=view;
        this.service=service;
        this.appointments=appointments;
        view.refresh().addActionListener(e->loadPlans());
        view.createPlan().addActionListener(e->createPlan());
        view.addStep().addActionListener(e->addStep());
        view.completeStep().addActionListener(e->completeStep());
        view.cancelStep().addActionListener(e->cancelStep());
        view.rescheduleStep().addActionListener(e -> rescheduleStep());
        view.bookFollowUp().addActionListener(e -> bookFollowUp());
        view.approve().addActionListener(e -> approvePlan());
        view.decline().addActionListener(e -> declinePlan());
        view.printPlan().addActionListener(e -> view.hienPhieu());
        view.followUp().addActionListener(e -> async(appointments::theoDoiTaiKhamDieuTri,
                rows -> TheoDoiTaiKhamDialog.hien(view, rows)));
        view.details().getSelectionModel().addListSelectionListener(e -> updateActions());
        view.completePlan().addActionListener(e->completePlan());
        view.cancelPlan().addActionListener(e->cancelPlan());
        view.plans().getSelectionModel().addListSelectionListener(e->{
            if(!e.getValueIsAdjusting())loadDetails();
        });
        loadPlans();
    }
    private void loadPlans() {
        loadPlans(view.selectedPlan());
    }

    private void loadPlans(String selectedPlan) {
        async(service::danhSach, rows -> {
            fill(view.planModel(), rows);
            view.selectPlan(selectedPlan);
        });
    }

    private void loadDetails() {
        int request = ++detailRequest;
        loadedPlan = null;
        String id = view.selectedPlan();
        view.detailModel().setRowCount(0);
        updateActions();
        if (id == null) return;
        async(() -> service.chiTiet(id), rows -> {
            if (request == detailRequest) {
                fill(view.detailModel(), rows);
                loadedPlan = id;
            }
        });
    }

    private void updateActions() {
        boolean idle = activeTasks == 0;
        boolean mayWrite = idle && service.coQuyenSua();
        boolean canRead = idle && appointments.coQuyen(Quyen.MEDICAL_RECORD_READ);
        boolean detailsLoaded = loadedPlan != null && Objects.equals(loadedPlan, view.selectedPlan());
        boolean activePlan = mayWrite && "DANG_THUC_HIEN".equals(view.selectedPlanStatus());
        boolean draft = mayWrite && "CHO_DONG_Y".equals(view.selectedPlanStatus());
        boolean pending = activePlan && "CHUA_THUC_HIEN".equals(view.selectedDetailStatus());
        boolean proposed = (activePlan || draft) && "CHO_DONG_Y".equals(view.selectedDetailStatus());
        view.refresh().setEnabled(idle);
        view.createPlan().setEnabled(mayWrite);
        view.addStep().setEnabled(activePlan || draft);
        view.completePlan().setEnabled(activePlan);
        view.cancelPlan().setEnabled(activePlan);
        view.completeStep().setEnabled(pending);
        view.cancelStep().setEnabled(pending || proposed);
        view.rescheduleStep().setEnabled(pending || proposed);
        view.bookFollowUp().setEnabled(activePlan && appointments.coQuyen(Quyen.REEXAM_SCHEDULE));
        view.approve().setEnabled((activePlan || draft) && detailsLoaded && !quotedPrices().isEmpty());
        view.decline().setEnabled(draft);
        view.printPlan().setEnabled(canRead && detailsLoaded);
        view.followUp().setEnabled(canRead);
    }

    private Map<Integer, BigDecimal> quotedPrices() {
        Map<Integer, BigDecimal> prices = new LinkedHashMap<>();
        DefaultTableModel details = view.detailModel();
        for (int row = 0; row < details.getRowCount(); row++) {
            if ("CHO_DONG_Y".equals(details.getValueAt(row, 7))
                    && details.getValueAt(row, 11) instanceof BigDecimal price) {
                prices.put(((Number) details.getValueAt(row, 0)).intValue(), price);
            }
        }
        return prices;
    }

    private void approvePlan() {
        String plan = view.selectedPlan();
        Map<Integer, BigDecimal> prices = quotedPrices();
        if (plan == null || !plan.equals(loadedPlan) || prices.isEmpty()) return;
        BigDecimal total = prices.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        String amount = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(total);
        if (JOptionPane.showConfirmDialog(view,
                "Ghi nhận bệnh nhân đồng ý " + prices.size() + " hạng mục đang chờ với tổng giá " + amount + " đ?",
                "Bệnh nhân đồng ý", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        async(() -> {
            service.dongYDieuTri(plan, prices);
            return null;
        }, unused -> loadPlans(plan));
    }

    private void declinePlan() {
        String plan = view.selectedPlan();
        if (plan == null) return;
        String reason = JOptionPane.showInputDialog(view, "Lý do bệnh nhân từ chối:");
        if (reason == null) return;
        async(() -> {
            service.tuChoiDieuTri(plan, reason);
            return null;
        }, unused -> loadPlans(plan));
    }

    private void rescheduleStep() {
        Integer id = view.selectedDetail();
        if (id == null) return;
        try {
            LocalDate date = LocalDate.parse(view.dueDate().getText().strip());
            async(() -> {
                service.doiNgayDuKien(id, date);
                return null;
            }, unused -> loadDetails());
        } catch (DateTimeParseException failure) {
            error(failure);
        }
    }

    private void bookFollowUp() {
        String plan = view.selectedPlan();
        if (plan == null) return;
        JTextField day = new JTextField(view.dueDate().getText().strip());
        JComboBox<Integer> duration = new JComboBox<>(LichHen.THOI_LUONG_HOP_LE.toArray(Integer[]::new));
        Object[] options = {"Ngày tái khám (yyyy-MM-dd)", day, "Thời lượng (phút)", duration};
        if (JOptionPane.showConfirmDialog(view, options, "Chọn ngày tái khám", JOptionPane.OK_CANCEL_OPTION)
                != JOptionPane.OK_OPTION) return;
        try {
            LocalDate date = LocalDate.parse(day.getText().strip());
            int minutes = (Integer) duration.getSelectedItem();
            async(() -> appointments.layGioTrongTaiKham(plan, date, minutes), times -> {
                if (times.isEmpty()) {
                    JOptionPane.showMessageDialog(view, "Bác sĩ không còn giờ trống trong ngày đã chọn.");
                    return;
                }
                JComboBox<LocalTime> time = new JComboBox<>(times.toArray(LocalTime[]::new));
                JTextField reason = new JTextField(24);
                Object[] fields = {"Giờ tái khám", time, "Nội dung tái khám", reason};
                if (JOptionPane.showConfirmDialog(view, fields, "Hẹn tái khám", JOptionPane.OK_CANCEL_OPTION)
                        != JOptionPane.OK_OPTION) return;
                LocalTime selected = (LocalTime) time.getSelectedItem();
                String note = reason.getText();
                async(() -> appointments.datLichTaiKham(plan, date.atTime(selected), note, minutes),
                        id -> JOptionPane.showMessageDialog(view, "Đã đặt lịch tái khám " + id + " lúc " + selected
                                + " ngày " + date + " (" + minutes + " phút)."));
            });
        } catch (DateTimeParseException failure) {
            error(failure);
        }
    }

    private void createPlan(){
        try{
            String id=view.planId().getText(),chart=view.chartId().getText(),visit=view.visitId().getText(),goal=view.goal().getText();
            LocalDate date=LocalDate.parse(view.planDate().getText().trim());
            async(()->{service.taoKeHoach(id,chart,visit,date,goal);
                return null;
                },x->{view.planId().setText("");
                view.goal().setText("");
                loadPlans(id.strip());
                JOptionPane.showMessageDialog(view,"Đã tạo kế hoạch điều trị.");
            });
        }catch(RuntimeException e) {
            error(e);
        }
    }

    private void addStep(){
        try{
            String id=view.selectedPlan();
            if(id==null)throw new IllegalArgumentException("Chọn kế hoạch trước.");
            String serviceId=view.serviceId().getText(),tooth=view.tooth().getText(),note=view.stepNote().getText();
            LocalDate planned=LocalDate.parse(view.dueDate().getText().trim());
            async(()->{service.themBuoc(id,serviceId,tooth,planned,note);
                return null;
                },x->{view.stepNote().setText("");
                loadDetails();
                JOptionPane.showMessageDialog(view,"Đã thêm bước điều trị.");
            });
        }catch(RuntimeException e){
            error(e);
        }
    }

    private void completeStep(){
        try{Integer id=view.selectedDetail();
            if(id==null)throw new IllegalArgumentException("Chọn bước cần hoàn thành.");
            String result=JOptionPane.showInputDialog(view,"Nhập kết quả thực hiện:","Hoàn thành bước",JOptionPane.QUESTION_MESSAGE);
            if(result==null)return;
            LocalDate date=LocalDate.now();
            async(()->{service.hoanThanhBuoc(id,date,result);
                return null;
                },x->{loadDetails();
                JOptionPane.showMessageDialog(view,"Đã cập nhật bước điều trị thành công.");
            });
        }catch(RuntimeException e){
            error(e);
        }
    }

    private void cancelStep(){
        try{Integer id=view.selectedDetail();
            if(id==null)throw new IllegalArgumentException("Chọn bước cần hủy.");
            String reason=JOptionPane.showInputDialog(view,"Lý do hủy bước:","Hủy bước",JOptionPane.QUESTION_MESSAGE);
            if(reason==null)
                return;
            async(()->{service.huyBuoc(id,reason);
                return null;
                },x->{loadDetails();
                JOptionPane.showMessageDialog(view,"Đã cập nhật bước điều trị thành công.");
            });
        }catch(RuntimeException e){
            error(e);
        }
    }

    private void completePlan(){
        String id=view.selectedPlan();
        if(id==null){
            error(new IllegalArgumentException("Chọn kế hoạch cần hoàn tất."));
            return;
        }
        int ok=JOptionPane.showConfirmDialog(view,"Hoàn tất kế hoạch đã chọn?","Xác nhận",JOptionPane.YES_NO_OPTION);
        if(ok!=JOptionPane.YES_OPTION)
            return;
        async(()->{service.hoanThanhKeHoach(id);
            return null;
            },x->{loadPlans();
            JOptionPane.showMessageDialog(view,"Đã hoàn tất kế hoạch.");
        });
    }

    private void cancelPlan(){
        String id=view.selectedPlan();
        if(id==null){
            error(new IllegalArgumentException("Chọn kế hoạch cần hủy."));
            return;
        }
        String reason=JOptionPane.showInputDialog(view,"Lý do hủy kế hoạch:","Hủy kế hoạch",JOptionPane.QUESTION_MESSAGE);
        if(reason==null)
            return;
        async(()->{service.huyKeHoach(id,reason);
            return null;
            },x->{loadPlans();
            JOptionPane.showMessageDialog(view,"Đã hủy kế hoạch điều trị.");
        });
    }

    private static void fill(DefaultTableModel model,List<Object[]> rows){
        model.setRowCount(0);
        for(Object[] row:rows)
            model.addRow(row);
    }

    private void error(Throwable t){
        JOptionPane.showMessageDialog(view,messageFor(t),"Kế hoạch điều trị",JOptionPane.ERROR_MESSAGE);
    }

    static String messageFor(Throwable failure){
        Throwable error = failure instanceof java.util.concurrent.ExecutionException
                && failure.getCause() != null ? failure.getCause() : failure;
        if(error instanceof KeHoachDieuTriKhongKhaDungException)
            return new KeHoachDieuTriKhongKhaDungException().getMessage();
        if(error instanceof AccessDeniedException)
            return "Bạn không có quyền thực hiện thao tác này hoặc phiên đăng nhập đã kết thúc.";
        if(error instanceof DuLieuDaThayDoiException || error instanceof KeHoachDieuTriDaThayDoiException)
            return error.getMessage();
        if(error instanceof DateTimeParseException)
            return "Nhập ngày đúng định dạng yyyy-MM-dd.";
        if(error instanceof IllegalArgumentException)
            return "Thông tin kế hoạch điều trị chưa hợp lệ. Vui lòng kiểm tra lại.";
        return "Không thể xử lý kế hoạch điều trị. Vui lòng thử lại sau.";
    }

    private <T>void async(Callable<T> task,Consumer<T> success){
        activeTasks++;
        updateActions();
        new SwingWorker<T,Void>(){
            @Override protected T doInBackground()throws Exception{
                return task.call();
            }
            @Override protected void done(){
                try{success.accept(get());
                }catch(Exception e){
                    error(e);
                } finally {
                    activeTasks--;
                    updateActions();
                }
            }
        }
        .execute();
    }
}
