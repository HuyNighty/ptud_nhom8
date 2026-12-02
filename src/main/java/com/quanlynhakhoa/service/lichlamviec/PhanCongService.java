package com.quanlynhakhoa.service.lichlamviec;

import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.model.lichlamviec.ThongTinPhanCong;
import com.quanlynhakhoa.model.lichlamviec.DuLieuPhanCong;
import com.quanlynhakhoa.entity.CaLamViec;
import com.quanlynhakhoa.dao.lichlamviec.PhanCongDao;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;

public final class PhanCongService {
    @FunctionalInterface public interface Connections { Connection open() throws SQLException; }

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final java.security.SecureRandom RANDOM=new java.security.SecureRandom();
    private final DesktopSession session;
    private final Connections connections;
    private final PhanCongDao dao=new PhanCongDao();
    private final AuthorizationService auth=new AuthorizationService(new RolePermissionPolicy());
    public PhanCongService(DesktopSession session,Connections connections){this.session=Objects.requireNonNull(session);this.connections=Objects.requireNonNull(connections);}
    public boolean canManage(){return auth.can(session,Quyen.WORKFORCE_MANAGE);}
    public boolean isActive(){return session.isActive();}
    public DuLieuPhanCong management(LocalDate from,LocalDate to,String keyword,String employee) throws SQLException {
        auth.require(session,Quyen.WORKFORCE_READ);range(from,to);
        try(var c=connections.open()){
            var data=new DuLieuPhanCong(dao.schedule(c,from,to,employee),dao.employees(c,keyword==null?"":keyword.trim()),dao.shifts(c),"");
            auth.require(session,Quyen.WORKFORCE_READ);return data;
        }
    }
    /** No caller-supplied employee ID: resolve only the trusted account association. */
    public DuLieuPhanCong mine(LocalDate from,LocalDate to) throws SQLException {
        auth.require(session,Quyen.SCHEDULE_SELF_READ);range(from,to);
        try(var c=connections.open()){
            String employee=dao.employeeForAccount(c,session.accountId());
            var rows=employee==null?List.<ThongTinPhanCong>of():dao.schedule(c,from,to,employee);
            auth.require(session,Quyen.SCHEDULE_SELF_READ);
            return new DuLieuPhanCong(rows,List.of(),List.of(),employee==null?"Tài khoản chưa liên kết với hồ sơ nhân viên.":"");
        }
    }
    public String create(String employee,String shift,LocalDate day,String task) throws SQLException {
        auth.require(session,Quyen.WORKFORCE_MANAGE);
        String nv=required(employee,10,"Chọn nhân viên."),ca=required(shift,10,"Chọn ca làm việc.");
        range(day,day);String work=required(task,200,"Nhiệm vụ phải có 1–200 ký tự.");
        return write(Quyen.WORKFORCE_MANAGE,c->{
            dao.lockEmployee(c,nv,day,true);CaLamViec chosen=dao.lockedShift(c,ca);
            checkAssignment(chosen,dao.schedule(c,day,day,nv),dao.maximumPerDay(c));
            StringBuilder code=new StringBuilder();for(int i=0;i<10;i++)code.append("0123456789ABCDEFGHJKMNPQRSTVWXYZ".charAt(RANDOM.nextInt(32)));
            String id=code.toString();
            dao.insert(c,id,nv,ca,day,work);dao.audit(c,session.accountId(),id,"Tạo phân công");return id;
        });
    }
    /** A new shift and its assignment commit together or are both rolled back. */
    public String createWithNewShift(String employee, String shiftName, java.time.LocalTime start,
                                     java.time.LocalTime end, LocalDate day, String task) throws SQLException {
        auth.require(session, Quyen.WORKFORCE_MANAGE);
        String nv = required(employee, 10, "Chọn nhân viên.");
        String name = required(shiftName, 50, "Tên ca phải có 1–50 ký tự.");
        range(day, day);
        String work = required(task, 200, "Nhiệm vụ phải có 1–200 ký tự.");
        validateShiftHours(start, end);
        return write(Quyen.WORKFORCE_MANAGE,c -> {
            dao.lockEmployee(c, nv, day, true);
            CaLamViec shift = new CaLamViec(newCode(), name, start, end);
            checkAssignment(shift, dao.schedule(c, day, day, nv), dao.maximumPerDay(c));
            dao.insertShift(c, shift);
            String id = newCode();
            dao.insert(c, id, nv, shift.id(), day, work);
            dao.audit(c, session.accountId(), id, "Tạo ca mới và phân công");
            return id;
        });
    }
    public static boolean canAdjustShift(ThongTinPhanCong task) {
        return task != null && "CHO_HIEU_LUC".equals(task.trangThai())
                && task.ngay().atTime(task.ca().batDau()).isAfter(LocalDateTime.now(CLINIC_ZONE));
    }

    public void adjustShift(String id, String originalShift, LocalTime start, LocalTime end) throws SQLException {
        auth.require(session, Quyen.WORKFORCE_MANAGE);
        String key = required(id, 10, "Chọn phân công.");
        String shiftId = required(originalShift, 10, "Chọn ca làm việc.");
        validateShiftHours(start, end);
        write(Quyen.WORKFORCE_MANAGE, c -> {
            auth.requireCurrent(session, Quyen.WORKFORCE_MANAGE, c);
            String employee = dao.assignmentEmployee(c, key);
            dao.lockEmployee(c, employee, null, true);
            var current = dao.assignmentForShiftEdit(c, key);
            if (!employee.equals(current.employee()) || !shiftId.equals(current.shift().id())) {
                throw new IllegalArgumentException("Ca đã thay đổi. Hãy tải lại.");
            }
            var day = current.day();
            var now = LocalDateTime.now(CLINIC_ZONE);
            if (!"CHO_HIEU_LUC".equals(current.status()) || !day.atTime(current.shift().batDau()).isAfter(now)
                    || !day.atTime(start).isAfter(now)) {
                throw new IllegalArgumentException("Chỉ đổi giờ của ca đang chờ và chưa bắt đầu.");
            }
            if (start.equals(current.shift().batDau()) && end.equals(current.shift().ketThuc())) return key;
            for (var assignment : dao.schedule(c, day, day, employee)) {
                if (!key.equals(assignment.id()) && !"DA_HUY".equals(assignment.trangThai())
                        && start.isBefore(assignment.ca().ketThuc()) && assignment.ca().batDau().isBefore(end)) {
                    throw new IllegalArgumentException("Giờ mới trùng phân công " + assignment.id() + ".");
                }
            }
            var newStart = day.atTime(start);
            var newEnd = day.atTime(end);
            var oldStart = day.atTime(current.shift().batDau());
            var oldEnd = day.atTime(current.shift().ketThuc());
            for (var appointment : dao.appointmentsForShiftEdit(c, employee, day)) {
                var from = appointment.start();
                var to = from.plusMinutes(appointment.duration());
                boolean wasCovered = !from.isBefore(oldStart) && !to.isAfter(oldEnd);
                boolean overlapsNew = from.isBefore(newEnd) && newStart.isBefore(to);
                boolean isCovered = !from.isBefore(newStart) && !to.isAfter(newEnd);
                if ((wasCovered || overlapsNew) && !isCovered) {
                    throw new IllegalArgumentException("Giờ mới không bao trọn lịch hẹn " + appointment.id()
                            + " (" + appointment.duration() + " phút).");
                }
            }
            dao.requireNoHandover(c, current);
            if (!newStart.isAfter(LocalDateTime.now(CLINIC_ZONE)) || !oldStart.isAfter(LocalDateTime.now(CLINIC_ZONE))) {
                throw new IllegalArgumentException("Ca đã tới giờ bắt đầu. Hãy tải lại.");
            }
            dao.moveToAdjustedShift(c, key, shiftId, newCode(), start, end);
            dao.audit(c, session.accountId(), key, "Đổi giờ ca từ " + current.shift().batDau() + "–"
                    + current.shift().ketThuc() + " thành " + start + "–" + end);
            auth.requireCurrent(session, Quyen.WORKFORCE_MANAGE, c);
            return key;
        });
    }

    private static void validateShiftHours(LocalTime start, LocalTime end) {
        if (start == null || end == null || !start.isBefore(end))
            throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu; không hỗ trợ ca qua đêm.");
        if (start.getSecond() != 0 || start.getNano() != 0 || end.getSecond() != 0 || end.getNano() != 0)
            throw new IllegalArgumentException("Nhập giờ theo HH:mm, không nhập giây.");
    }

    private static String newCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 10; i++) code.append("0123456789ABCDEFGHJKMNPQRSTVWXYZ".charAt(RANDOM.nextInt(32)));
        return code.toString();
    }
    /** PO APPROVED 01/11/2026: UI hint; DAO conditional UPDATE remains authoritative. */
    public static boolean canCancelStatus(String status) { return "CHO_HIEU_LUC".equals(status); }
    public void cancel(String id,String reason) throws SQLException {
        auth.require(session,Quyen.WORKFORCE_MANAGE);
        String key=required(id,10,"Chọn phân công."),why=required(reason,300,"Lý do hủy phải có 1–300 ký tự.");
        write(Quyen.WORKFORCE_MANAGE,c->{String nv=dao.assignmentEmployee(c,key);dao.lockEmployee(c,nv,null,false);dao.cancel(c,key,why);dao.audit(c,session.accountId(),key,"Hủy phân công");return key;});
    }
    public void startTask(String id) throws SQLException {
        transitionTask(id, true);
    }

    public void completeTask(String id) throws SQLException {
        transitionTask(id, false);
    }

    private void transitionTask(String id, boolean start) throws SQLException {
        auth.require(session, Quyen.SCHEDULE_SELF_READ);
        String key = required(id, 10, "Chọn phân công.");
        write(Quyen.SCHEDULE_SELF_READ, c -> {
            dao.transitionOwnTask(c, key, session.accountId(), start, LocalDate.now());
            dao.audit(c, session.accountId(), key, start ? "Bắt đầu nhiệm vụ" : "Hoàn thành nhiệm vụ");
            return key;
        });
    }

    private interface Work {String run(Connection c) throws SQLException;}
    private String write(Quyen permission, Work work) throws SQLException {
        auth.require(session,permission);
        try(var c=connections.open()){
            if(!c.getAutoCommit())throw new SQLException("Cần kết nối JDBC mới.");
            dao.requireDevDatabase(c); // Guard BEFORE any write or transaction.
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);c.setAutoCommit(false);
            boolean committing=false;
            try {
                auth.require(session,permission);String result=work.run(c);
                auth.require(session,permission);committing=true;c.commit();return result;
            } catch(SQLException|RuntimeException e){
                try{c.rollback();}catch(SQLException rollback){e.addSuppressed(rollback);}
                if(committing)throw new SQLException("Chưa xác định kết quả lưu. Hãy tải lại trước khi thử lại.",e);
                if(e instanceof SQLException sql && (sql.getErrorCode()==2601||sql.getErrorCode()==2627))throw new IllegalArgumentException("Phân công hoặc mã đã tồn tại. Hãy tải lại.");
                throw e;
            }
        }
    }
    public static void checkAssignment(CaLamViec chosen,List<ThongTinPhanCong> existing,int maximum){
        if(!chosen.batDau().isBefore(chosen.ketThuc()))throw new IllegalArgumentException("Ca không hợp lệ; không hỗ trợ ca qua đêm.");
        var active=existing.stream().filter(p->!"DA_HUY".equals(p.trangThai())).toList();
        if(active.size()>=maximum)throw new IllegalArgumentException("Nhân viên đã đủ số ca tối đa trong ngày.");
        if(active.stream().anyMatch(p->chosen.batDau().isBefore(p.ca().ketThuc())&&p.ca().batDau().isBefore(chosen.ketThuc())))throw new IllegalArgumentException("Ca làm việc bị trùng giờ với phân công hiện có.");
    }
    public static void range(LocalDate from,LocalDate to){
        if(from==null||to==null||from.isAfter(to)||from.getYear()<1||to.getYear()>9999)throw new IllegalArgumentException("Khoảng ngày không hợp lệ (yyyy-MM-dd).");
    }
    private static String required(String s,int max,String error){s=s==null?"":s.trim();if(s.isEmpty()||s.length()>max)throw new IllegalArgumentException(error);return s;}
}
