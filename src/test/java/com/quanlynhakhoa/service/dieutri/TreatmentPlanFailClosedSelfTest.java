package com.quanlynhakhoa.service.dieutri;

import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.AccessDeniedException;
import com.quanlynhakhoa.security.KetQuaDangNhap;
import com.quanlynhakhoa.enums.VaiTroHeThong;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.time.LocalDate;
import java.util.List;

/** Service gate and transaction checks without a live database. */
public final class TreatmentPlanFailClosedSelfTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    @FunctionalInterface private interface Call { void run() throws Exception; }
    private static void rejects(Class<? extends Throwable> type, Call call) {
        try { call.run(); }
        catch (Throwable failure) {
            check(type.isInstance(failure), "Unexpected failure: " + failure.getClass().getSimpleName());
            return;
        }
        throw new AssertionError("False success");
    }
    private static DesktopSession session(VaiTroHeThong role) {
        return DesktopSession.fromSuccessfulLogin(new KetQuaDangNhap(true, "SYNTHETIC", role, false));
    }
    private static List<Call> mutations(KeHoachDieuTriService service) {
        return List.of(
            () -> service.taoKeHoach("KH01", "HS01", "PK01", LocalDate.now(), "Thử nghiệm"),
            () -> service.themBuoc("KH01", "DV01", "16", LocalDate.now(), ""),
            () -> service.hoanThanhBuoc(1, LocalDate.now(), "Thử nghiệm"),
            () -> service.huyBuoc(1, "Lý do"),
            () -> service.doiNgayDuKien(1, LocalDate.now()),
            () -> service.dongYDieuTri("KH01", java.util.Map.of(1, java.math.BigDecimal.valueOf(125000))),
            () -> service.tuChoiDieuTri("KH01", "Lý do"),
            () -> service.hoanThanhKeHoach("KH01"),
            () -> service.huyKeHoach("KH01", "Lý do"));
    }
    private static void checkCancellation(boolean ownsPlan, boolean auditFails, List<String> expected)
            throws Exception {
        List<String> events = new ArrayList<>();
        SQLException auditFailure = new SQLException("Synthetic audit failure");
        Connection connection = proxy(Connection.class, (p, method, args) -> {
            switch (method.getName()) {
                case "setAutoCommit" -> events.add(Boolean.FALSE.equals(args[0]) ? "begin" : "autocommit");
                case "prepareStatement" -> {
                    String sql = (String) args[0];
                    return proxy(PreparedStatement.class, (statement, operation, values) -> {
                        switch (operation.getName()) {
                            case "executeQuery" -> {
                                boolean ownedQuery = sql.startsWith("SELECT 1 FROM dbo.KeHoachDieuTri");
                                if (ownedQuery) events.add("ownership");
                                return proxy(ResultSet.class, new InvocationHandler() {
                                    private boolean read;
                                    @Override
                                    public Object invoke(Object row, java.lang.reflect.Method getter, Object[] columns) {
                                        return switch (getter.getName()) {
                                            case "next" -> {
                                                if (read) yield false;
                                                read = true;
                                                yield !ownedQuery || ownsPlan;
                                            }
                                            case "getString" -> switch ((int) columns[0]) {
                                                case 1 -> "DOCTOR";
                                                case 2 -> "HOAT_DONG";
                                                case 4 -> "DANG_LAM_VIEC";
                                                default -> throw new AssertionError(getter);
                                            };
                                            case "getBoolean" -> false;
                                            case "getObject" -> "BS01";
                                            case "close" -> null;
                                            default -> throw new AssertionError(getter);
                                        };
                                    }
                                });
                            }
                            case "executeUpdate" -> {
                                if (sql.startsWith("UPDATE dbo.KeHoachDieuTri")) events.add("cancel plan");
                                else if (sql.startsWith("UPDATE dbo.ChiTietDieuTri")) events.add("cancel pending steps");
                                else if (sql.startsWith("INSERT INTO dbo.NhatKyThaoTac")) {
                                    events.add("audit");
                                    if (auditFails) throw auditFailure;
                                } else throw new AssertionError(sql);
                                return 1;
                            }
                            case "setString", "setNString", "setQueryTimeout", "close" -> { }
                            default -> throw new AssertionError(operation);
                        }
                        return null;
                    });
                }
                case "commit", "rollback", "close" -> events.add(method.getName());
                default -> throw new AssertionError(method);
            }
            return null;
        });
        KeHoachDieuTriService service = new KeHoachDieuTriService(session(VaiTroHeThong.DOCTOR), () -> connection);
        Call cancel = () -> service.huyKeHoach("KH01", "Lý do");
        if (!ownsPlan) rejects(AccessDeniedException.class, cancel);
        else if (auditFails) rejects(SQLException.class, cancel);
        else cancel.run();
        check(events.equals(expected), "Unexpected cancellation sequence " + events);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    public static void main(String[] args) throws Exception {
        rejects(IllegalArgumentException.class, () -> new KeHoachDieuTriService(null));
        int[] opens = {0};
        SQLException offline = new SQLException("Synthetic offline");
        for (VaiTroHeThong role : VaiTroHeThong.values()) {
            DesktopSession actor = session(role);
            KeHoachDieuTriService service = new KeHoachDieuTriService(actor, () -> {
                opens[0]++;
                throw offline;
            });
            if (role == VaiTroHeThong.DOCTOR) {
                for (Call mutation : mutations(service)) rejects(SQLException.class, mutation);
                rejects(IllegalArgumentException.class, () -> service.huyBuoc(0, ""));
            } else {
                for (Call mutation : mutations(service)) rejects(AccessDeniedException.class, mutation);
            }
            Class<? extends Throwable> readFailure =
                    role == VaiTroHeThong.DOCTOR || role == VaiTroHeThong.SYSTEM_ADMIN
                            ? SQLException.class : AccessDeniedException.class;
            rejects(readFailure, service::danhSach);
            rejects(readFailure, () -> service.chiTiet("KH01"));

            actor.logout();
            for (Call mutation : mutations(service)) rejects(AccessDeniedException.class, mutation);
            rejects(AccessDeniedException.class, service::danhSach);
            rejects(AccessDeniedException.class, () -> service.chiTiet("KH01"));
        }
        check(opens[0] == 13, "Only authorized, valid requests may open JDBC");
        checkCancellation(true, false, List.of("begin", "ownership", "cancel plan", "cancel pending steps",
                "audit", "commit", "close"));
        checkCancellation(false, false, List.of("begin", "ownership", "rollback", "close"));
        checkCancellation(true, true, List.of("begin", "ownership", "cancel plan", "cancel pending steps",
                "audit", "rollback", "close"));
        System.out.println("PASS: Treatment plan authorization and transactions (" + checks + " checks).");
    }
}
