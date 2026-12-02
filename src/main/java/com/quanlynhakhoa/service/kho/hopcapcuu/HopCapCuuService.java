package com.quanlynhakhoa.service.kho.hopcapcuu;

import com.quanlynhakhoa.model.kho.DongKiemTraCapCuu;
import com.quanlynhakhoa.config.phattrien.TeamDevConnection;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.RolePermissionPolicy;
import com.quanlynhakhoa.dao.kho.hopcapcuu.HopCapCuuDao;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public final class HopCapCuuService {
    private final DesktopSession session;
    private final AuthorizationService authorization = new AuthorizationService(new RolePermissionPolicy());
    private final HopCapCuuDao dao = new HopCapCuuDao();

    public HopCapCuuService(DesktopSession session) {
        if (session == null) throw new IllegalArgumentException("Cần phiên đăng nhập.");
        this.session = session;
    }

    public List<Object[]> danhMuc() throws SQLException {
        authorization.require(session, Quyen.EMERGENCY_KIT_CHECK);
        return dao.danhMuc();
    }

    public List<Object[]> lichSu() throws SQLException {
        authorization.require(session, Quyen.EMERGENCY_KIT_CHECK);
        return dao.lichSu();
    }

    public List<Object[]> chiTiet(String id) throws SQLException {
        authorization.require(session, Quyen.EMERGENCY_KIT_CHECK);
        return dao.chiTiet(code(id));
    }

    public void ghiKiemTra(String id, String note, List<DongKiemTraCapCuu> lines) throws SQLException {
        authorization.require(session, Quyen.EMERGENCY_KIT_CHECK);
        String checkId = code(id);
        if (note != null && note.trim().length() > 500) throw new IllegalArgumentException("Ghi chú tối đa 500 ký tự.");
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("Không có danh mục nào để kiểm tra.");
        HashSet<String> seen = new HashSet<>();
        List<DongKiemTraCapCuu> checkedLines = new ArrayList<>(lines.size());

        for (DongKiemTraCapCuu line : lines) {
            if (line == null || line.actualQuantity() < 0) {
                throw new IllegalArgumentException("Chi tiết kiểm tra không hợp lệ.");
            }
            String itemId = code(line.itemId());
            if (!seen.add(itemId)) throw new IllegalArgumentException("Mục kiểm tra bị lặp: " + itemId);
            LocalDate expiry = line.expiry();
            if (expiry != null && (expiry.getYear() < 1 || expiry.getYear() > 9999)) {
                throw new IllegalArgumentException("Hạn dùng của mục " + itemId + " phải nằm trong năm 0001–9999.");
            }
            // Keep the stored catalog key for lookup and FK binding, including its case.
            checkedLines.add(line);
        }

        try (Connection con = TeamDevConnection.open()) {
            con.setAutoCommit(false);
            try {
                authorization.requireCurrent(session, Quyen.EMERGENCY_KIT_CHECK, con);
                dao.ghiKiemTra(con, session.accountId(), checkId, note == null || note.isBlank() ? null : note.trim(), checkedLines);
                con.commit();
            } catch (SQLException | RuntimeException error) {
                try {
                    con.rollback();
                } catch (SQLException rollback) {
                    error.addSuppressed(rollback);
                }
                throw error;
            }
        }
    }

    private static String code(String value) {
        String s = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!s.matches("[A-Z0-9_-]{1,10}")) throw new IllegalArgumentException("Mã kiểm tra/mục bắt buộc, tối đa 10 ký tự A-Z, 0-9, _ hoặc -.");
        return s;
    }


}
