package com.quanlynhakhoa.service.nhansu;

import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.dao.nhansu.BanGiaoCaDao;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.service.lichlamviec.PhanCongService;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public final class BanGiaoCaService {
    private static final Quyen HANDOVER = Quyen.SHIFT_HANDOVER_MANAGE;
    private final DesktopSession session;
    private final PhanCongService.Connections connections;
    private final AuthorizationService auth = new AuthorizationService(new RolePermissionPolicy());
    private final BanGiaoCaDao dao = new BanGiaoCaDao();

    public BanGiaoCaService(DesktopSession session) {
        this(session, TeamDevConnection::open);
    }

    public BanGiaoCaService(DesktopSession session, PhanCongService.Connections connections) {
        this.session = session;
        this.connections = connections;
    }

    public boolean isActive() { return auth.can(session, HANDOVER); }
    public boolean canViewAll() { return auth.can(session, Quyen.WORKFORCE_READ); }

    public List<BanGiaoCaDao.Row> list(boolean all) throws SQLException {
        auth.require(session, HANDOVER);
        Quyen scope = all ? Quyen.WORKFORCE_READ : HANDOVER;
        auth.require(session, scope);
        try (var c = connections.open()) {
            var rows = dao.list(c, session.accountId(), all);
            auth.require(session, scope);
            return rows;
        }
    }

    public List<BanGiaoCaDao.Choice> choices(LocalDate day) throws SQLException {
        auth.require(session, HANDOVER);
        PhanCongService.range(day, day);
        try (var c = connections.open()) {
            var totals = new HashMap<String, BigDecimal>();
            var choices = new ArrayList<BanGiaoCaDao.Choice>();
            for (var choice : dao.choices(c, session.accountId(), day)) {
                String assignment = choice.giver().id();
                if (!totals.containsKey(assignment)) {
                    totals.put(assignment, dao.expectedCash(c, session.accountId(), day, assignment, false));
                }
                choices.add(new BanGiaoCaDao.Choice(choice.giver(), choice.recipient(), totals.get(assignment)));
            }
            auth.require(session, HANDOVER);
            return List.copyOf(choices);
        }
    }

    public void create(LocalDate day, String giver, String recipient, String content, boolean discrepancy) throws SQLException {
        create(day, giver, recipient, content, discrepancy, null);
    }

    public void create(LocalDate day, String giver, String recipient, String content, boolean discrepancy,
                       BigDecimal preview) throws SQLException {
        auth.require(session, HANDOVER);
        PhanCongService.range(day, day);
        String from = key(giver);
        String to = key(recipient);
        String note = GiaoDichNhanSu.text(content, 1000, true, "Nội dung bàn giao");
        String id = GiaoDichNhanSu.id();
        write(id, "Tạo bàn giao", c -> {
            BigDecimal expected = dao.expectedCash(c, session.accountId(), day, from, true);
            boolean changed = expected == null ? preview != null : preview == null || expected.compareTo(preview) != 0;
            if (changed) throw new IllegalArgumentException("Số tiền dự kiến đã thay đổi. Hãy mở lại bàn giao để kiểm tra.");
            dao.insert(c, id, session.accountId(), day, from, to, note, discrepancy, expected);
        });
    }

    public void confirm(String id, boolean discrepancy, String note) throws SQLException {
        confirm(id, discrepancy, note, null);
    }

    public void confirm(String id, boolean discrepancy, String note, BigDecimal counted) throws SQLException {
        auth.require(session, HANDOVER);
        String key = key(id);
        String checked = GiaoDichNhanSu.text(note, 500, discrepancy, "Ghi chú xác nhận");
        BigDecimal actual = counted == null ? null : validateCountedCash(counted);
        write(key, "Xác nhận bàn giao", c -> dao.confirm(c, key, session.accountId(), discrepancy, checked, actual));
    }

    public static BigDecimal validateCountedCash(BigDecimal counted) {
        if (counted == null || counted.signum() < 0 || counted.stripTrailingZeros().scale() > 0
                || counted.compareTo(new BigDecimal("999999999999999999")) > 0) {
            throw new IllegalArgumentException("Tiền thực đếm phải là số nguyên đồng, từ 0 đến 18 chữ số.");
        }
        return counted.setScale(0);
    }

    public void cancel(String id, String reason) throws SQLException {
        auth.require(session, HANDOVER);
        String key = key(id);
        String checked = GiaoDichNhanSu.text(reason, 300, true, "Lý do hủy");
        write(key, "Hủy bàn giao", c -> dao.cancel(c, key, session.accountId(), checked));
    }

    private void write(String id, String action, GiaoDichNhanSu.Work operation) throws SQLException {
        try (var c = connections.open()) {
            GiaoDichNhanSu.write(c, auth, session, HANDOVER, tx -> {
                operation.run(tx);
                dao.audit(tx, id, session.accountId(), action);
            });
        }
    }

    private static String key(String id) {
        return GiaoDichNhanSu.text(id, 10, true, "Mã");
    }
}
