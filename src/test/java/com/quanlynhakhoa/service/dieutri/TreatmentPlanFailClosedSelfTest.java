package com.quanlynhakhoa.service.dieutri;

import com.quanlynhakhoa.config.ConnectionProvider;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.KetQuaDangNhap;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Authorization and input-boundary checks; the injected connection provider must never be called. */
public final class TreatmentPlanFailClosedSelfTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }

    @FunctionalInterface private interface Call { void run() throws Exception; }

    private static void rejects(Class<? extends Throwable> expected, Call call) {
        try {
            call.run();
        } catch (Throwable failure) {
            check(expected.isInstance(failure), "Expected " + expected.getSimpleName() + " but got " + failure);
            return;
        }
        throw new AssertionError("Expected " + expected.getSimpleName());
    }

    private static DesktopSession session(VaiTroHeThong role) {
        return DesktopSession.fromSuccessfulLogin(new KetQuaDangNhap(true, "SYNTHETIC", role, false));
    }

    private static List<Call> validMutations(KeHoachDieuTriService service) {
        return List.of(
                () -> service.taoKeHoach("KH01", "HS01", "PK01", LocalDate.now(), "Điều trị thử"),
                () -> service.themBuoc("KH01", "DV01", "16", LocalDate.now(), "Ghi chú"),
                () -> service.hoanThanhBuoc(1, LocalDate.now(), "Kết quả"),
                () -> service.huyBuoc(1, "Lý do"),
                () -> service.hoanThanhKeHoach("KH01"),
                () -> service.huyKeHoach("KH01", "Lý do"));
    }

    public static void main(String[] args) throws Exception {
        AtomicInteger connectionAttempts = new AtomicInteger();
        ConnectionProvider noDatabase = () -> {
            connectionAttempts.incrementAndGet();
            throw new SQLException("Test must not open a database connection");
        };
        rejects(IllegalArgumentException.class, () -> new KeHoachDieuTriService(null, noDatabase));
        rejects(IllegalArgumentException.class, () -> new KeHoachDieuTriService(session(VaiTroHeThong.DOCTOR), null));

        for (VaiTroHeThong role : VaiTroHeThong.values()) {
            DesktopSession actor = session(role);
            KeHoachDieuTriService service = new KeHoachDieuTriService(actor, noDatabase);
            if (role != VaiTroHeThong.DOCTOR) {
                for (Call mutation : validMutations(service)) rejects(AccessDeniedException.class, mutation);
            }
            if (role != VaiTroHeThong.DOCTOR && role != VaiTroHeThong.SYSTEM_ADMIN) {
                rejects(AccessDeniedException.class, service::danhSach);
                rejects(AccessDeniedException.class, () -> service.chiTiet("KH01"));
            }
            actor.logout();
            for (Call mutation : validMutations(service)) rejects(AccessDeniedException.class, mutation);
            rejects(AccessDeniedException.class, service::danhSach);
            rejects(AccessDeniedException.class, () -> service.chiTiet("KH01"));
        }

        KeHoachDieuTriService doctor = new KeHoachDieuTriService(session(VaiTroHeThong.DOCTOR), noDatabase);
        rejects(IllegalArgumentException.class, () -> doctor.taoKeHoach(null, "HS01", null, LocalDate.now(), "Mục tiêu"));
        rejects(IllegalArgumentException.class, () -> doctor.themBuoc("KH01", "DV01", "", LocalDate.now(), ""));
        rejects(IllegalArgumentException.class, () -> doctor.hoanThanhBuoc(0, LocalDate.now(), "Kết quả"));
        rejects(IllegalArgumentException.class, () -> doctor.huyBuoc(0, "Lý do"));
        rejects(IllegalArgumentException.class, () -> doctor.hoanThanhKeHoach(" "));
        rejects(IllegalArgumentException.class, () -> doctor.huyKeHoach("KH01", " "));
        check(connectionAttempts.get() == 0, "permission and validation failures never open JDBC");
        System.out.println("PASS: TREATMENT PLAN ACCESS/INPUT BOUNDARY (" + checks + " checks; no JDBC/database).");
    }
}
