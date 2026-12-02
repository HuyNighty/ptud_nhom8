package com.quanlynhakhoa.service.kho.cungung;

import com.quanlynhakhoa.dao.kho.cungung.FefoKhoDao;
import com.quanlynhakhoa.model.kho.DongYeuCauCungUng;
import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.dao.kho.cungung.YeuCauCungUngDao;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;

/** Requester operations are SUPPLY_REQUEST; approval and issuing require INVENTORY_MANAGE. */
public final class YeuCauCungUngService {
    private final DesktopSession session;
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());
    private final YeuCauCungUngDao dao = new YeuCauCungUngDao();

    public YeuCauCungUngService(DesktopSession session) {
        if (session == null) throw new IllegalArgumentException("Cần phiên đăng nhập.");
        this.session = session;
    }

    public boolean canRequest() {
        return authorization.can(session, Quyen.SUPPLY_REQUEST);
    }

    public boolean canManage() {
        return authorization.can(session, Quyen.INVENTORY_MANAGE);
    }

    public List<Object[]> danhSachCuaToi() throws SQLException {
        authorization.require(session, Quyen.SUPPLY_REQUEST);
        return dao.danhSachCuaToi(session.accountId());
    }

    public List<Object[]> danhSachChoKho() throws SQLException {
        authorization.require(session, Quyen.INVENTORY_READ);
        return dao.danhSachChoKho();
    }

    public List<Object[]> chiTiet(String requestId) throws SQLException {
        if (canManage()) return dao.chiTiet(code(requestId, "Mã yêu cầu"), session.accountId(), true);
        authorization.require(session, Quyen.SUPPLY_REQUEST);
        return dao.chiTiet(code(requestId, "Mã yêu cầu"), session.accountId(), false);
    }

    public void taoYeuCau(String requestId, String reason, List<DongYeuCauCungUng> lines) throws SQLException {
        authorization.require(session, Quyen.SUPPLY_REQUEST);
        String id = code(requestId, "Mã yêu cầu");
        required(reason, 300, "Lý do");
        if (lines == null || lines.isEmpty() || lines.size() > 30) throw new IllegalArgumentException("Yêu cầu cần từ 1 đến 30 dòng hàng.");

        for (DongYeuCauCungUng line : lines) {
            if (line == null || !("THUOC".equals(line.itemType()) || "VATTU".equals(line.itemType())) || line.quantity() <= 0) {
                throw new IllegalArgumentException("Loại hàng và số lượng từng dòng không hợp lệ.");
            }
            code(line.itemCode(), "Mã thuốc/vật tư");
        }
        transaction(con -> dao.taoYeuCau(con, session.accountId(), id, reason.trim(), lines));
    }

    public void duyet(String requestId) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        String id = code(requestId, "Mã yêu cầu");
        transaction(con -> dao.duyet(con, session.accountId(), id));
    }

    public void tuChoi(String requestId, String reason) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        String id = code(requestId, "Mã yêu cầu");
        required(reason, 500, "Lý do từ chối");
        transaction(con -> dao.tuChoi(con, session.accountId(), id, reason.trim()));
    }

    public List<FefoKhoDao.Allocation> goiY(String requestId) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        try(Connection con=TeamDevConnection.open()) {
            return FefoKhoDao.suggest(con,code(requestId,"Mã yêu cầu"));
        }
    }

    public List<String> lichSuCapPhat(String requestId) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        try(Connection con=TeamDevConnection.open()) {
            return FefoKhoDao.history(con,code(requestId,"Mã yêu cầu"));
        }
    }

    public boolean capPhat(String requestId, String voucherId, String department, String receiver,
                           String reason, List<FefoKhoDao.Allocation> allocations) throws SQLException {
        authorization.require(session, Quyen.INVENTORY_MANAGE);
        String request = code(requestId, "Mã yêu cầu"), voucher = code(voucherId, "Mã phiếu xuất");
        required(department, 100, "Bộ phận nhận");
        optional(receiver, 100, "Người nhận");
        optional(reason, 300, "Lý do");
        if (allocations == null || allocations.isEmpty()) throw new IllegalArgumentException("Không có lô đủ điều kiện cấp.");
        boolean[] partial = new boolean[1];
        transaction(con -> {
            authorization.requireCurrent(session,Quyen.INVENTORY_MANAGE,con);
            partial[0]=dao.capPhat(con,session.accountId(),request,voucher,department.trim(),clean(receiver),clean(reason),allocations);
        });
        return partial[0];
    }

    private static void transaction(SqlAction action) throws SQLException {
        try (Connection con = TeamDevConnection.open()) {
            con.setAutoCommit(false);
            try {
                action.run(con);
                con.commit();
            } catch (SQLException | RuntimeException failure) {
                try {
                    con.rollback();
                } catch (SQLException rollback) {
                    failure.addSuppressed(rollback);
                }
                throw failure;
            }
        }
    }

    private static String code(String value, String label) {
        String s = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!s.matches("[A-Z0-9_-]{1,10}")) throw new IllegalArgumentException(label + " bắt buộc, tối đa 10 ký tự A-Z, 0-9, _ hoặc -.");
        return s;
    }

    private static void required(String value, int max, String label) {
        if (value == null || value.trim().isEmpty() || value.trim().length() > max) throw new IllegalArgumentException(label + " bắt buộc và tối đa " + max + " ký tự.");
    }

    private static void optional(String value, int max, String label) {
        if (value != null && value.trim().length() > max) throw new IllegalArgumentException(label + " tối đa " + max + " ký tự.");
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @FunctionalInterface
    private interface SqlAction {
        void run(Connection con) throws SQLException;
    }



}
