package com.quanlynhakhoa.service.nhansu;

import com.quanlynhakhoa.dao.lichlamviec.PhanCongDao;
import com.quanlynhakhoa.enums.Quyen;
import com.quanlynhakhoa.security.AuthorizationService;
import com.quanlynhakhoa.security.DesktopSession;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

final class GiaoDichNhanSu {
    @FunctionalInterface
    interface Work {
        void run(Connection connection) throws SQLException;
    }

    static void write(Connection connection, AuthorizationService auth, DesktopSession session,
                      Quyen permission, Work work) throws SQLException {
        if (!connection.getAutoCommit()) throw new SQLException("Cần kết nối JDBC mới.");
        new PhanCongDao().requireDevDatabase(connection);
        connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        connection.setAutoCommit(false);
        boolean committing = false;
        try {
            auth.requireCurrent(session, permission, connection);
            work.run(connection);
            auth.requireCurrent(session, permission, connection);
            committing = true;
            connection.commit();
        } catch (SQLException | RuntimeException failure) {
            try {
                connection.rollback();
            } catch (SQLException rollback) {
                failure.addSuppressed(rollback);
            }
            if (committing) throw new SQLException("Chưa xác định kết quả lưu. Hãy tải lại trước khi thử lại.", failure);
            throw failure;
        }
    }

    static String id() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    static String text(String value, int max, boolean required, String field) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > max || (required && normalized.isEmpty())) {
            throw new IllegalArgumentException(field + (required ? " phải có 1–" : " tối đa ") + max + " ký tự.");
        }
        return normalized;
    }

    private GiaoDichNhanSu() {}
}
