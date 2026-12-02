package com.quanlynhakhoa.config.phattrien;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;

public final class FinalDevSql {
    private record Migration(String file, String marker) {}

    private static final List<Migration> MIGRATIONS = List.of(
            new Migration("V10__inventory_fefo_allocations.sql", "OBJECT_ID('dbo.PhanBoCapPhat','U')"),
            new Migration("V11__inventory_supplier_returns.sql", "OBJECT_ID('dbo.TraNhaCungCap','U')"),
            new Migration("V12__clinical_appointment_duration.sql", "COL_LENGTH('dbo.LichHen','thoiLuongPhut')"),
            new Migration("V13__clinical_consent_prices.sql", "COL_LENGTH('dbo.ChiTietDieuTri','donGiaChot')"),
            new Migration("V14__workforce_cash_handover.sql", "COL_LENGTH('dbo.BanGiaoCa','tienMatDuKien')"));

    private FinalDevSql() {}

    static void install(Connection admin, Path root, String database) throws SQLException, IOException {
        if (!admin.getAutoCommit() || !database.matches("N08Dev_[0-9a-f]{8}")
                || !database.equals(scalar(admin, "SELECT DB_NAME()"))) {
            throw new SQLException("Expected an isolated development database and a fresh admin connection.");
        }
        if (scalar(admin, "SELECT OBJECT_ID('dbo.DongTienHoaDon','V')") == null) {
            throw new SQLException("V8 Billing is required before the final migrations.");
        }
        boolean missingEarlier = false;
        for (var migration : MIGRATIONS) {
            boolean present = hasMigration(admin, migration);
            if (present && missingEarlier) throw new SQLException("Unexpected migration order near " + migration.file());
            if (!present) missingEarlier = true;
        }
        for (var migration : MIGRATIONS) {
            if (!hasMigration(admin, migration)) {
                execute(admin, root.resolve("sql/bootstrap").resolve(migration.file()));
                if (!hasMigration(admin, migration)) throw new SQLException("Missing marker after " + migration.file());
                System.out.println("Applied " + migration.file());
            }
        }
        execute(admin, root.resolve("sql/dev/N08_FINAL_GRANTS.sql"));
    }

    private static boolean hasMigration(Connection connection, Migration migration) throws SQLException {
        return scalar(connection, "SELECT " + migration.marker()) != null;
    }

    private static Object scalar(Connection c, String sql) throws SQLException {
        try (var s = c.createStatement()) {
            s.setQueryTimeout(10);
            try (var r = s.executeQuery(sql)) {
                if (!r.next()) throw new SQLException("Expected metadata row.");
                return r.getObject(1);
            }
        }
    }

    private static void execute(Connection c, Path path) throws SQLException, IOException {
        try (var s = c.createStatement()) {
            s.setQueryTimeout(60);
            s.execute(Files.readString(path, StandardCharsets.UTF_8));
        } catch (SQLException e) {
            throw new SQLException(path.getFileName() + ": " + e.getMessage(), e.getSQLState(), e.getErrorCode(), e);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !("--check".equals(args[0]) || "--apply".equals(args[0]))) {
            throw new IllegalArgumentException("Use --check or --apply.");
        }
        Path root = Path.of("").toAbsolutePath();
        // Require an explicit local config in this checkout for the admin command.
        var config = new Properties();
        try (var reader = Files.newBufferedReader(root.resolve(".n08-dev.local.properties"), StandardCharsets.UTF_8)) {
            config.load(reader);
        }
        String database = config.getProperty("dev.database", "");
        int port = Integer.parseInt(config.getProperty("dev.port", ""));
        if (!database.matches("N08Dev_[0-9a-f]{8}") || port < 1 || port > 65535
                || !("n08dev_" + database.substring(7)).equals(config.getProperty("dev.user"))) {
            throw new IllegalArgumentException("Invalid local SQL development config.");
        }
        if ("--apply".equals(args[0])) {
            String username = System.getenv("N08_FINAL_SQL_ADMIN_USER");
            String password = System.getenv("N08_FINAL_SQL_ADMIN_PASSWORD");
            if (username == null || !username.matches("[a-zA-Z0-9._-]{1,60}") || password == null || password.isBlank()) {
                throw new IllegalArgumentException("Missing local SQL administrator credentials.");
            }
            String url = "jdbc:sqlserver://127.0.0.1:" + port + ";databaseName=" + database
                    + ";encrypt=true;trustServerCertificate=true;loginTimeout=8;applicationName=N08-Final-Integration";
            try (var c = DriverManager.getConnection(url, username, password)) {
                install(c, root, database);
            }
        }
        try (var c = TeamDevConnection.open()) {
            for (var migration : MIGRATIONS) {
                if (!hasMigration(c, migration)) throw new SQLException("Missing schema or read permission: " + migration.file());
            }
            var writable = (Number) scalar(c, """
                    SELECT CASE WHEN
                        HAS_PERMS_BY_NAME('dbo.PhanCong','OBJECT','UPDATE','maCa','COLUMN')=1
                        AND HAS_PERMS_BY_NAME('dbo.BanGiaoCa','OBJECT','UPDATE','tienMatThucDem','COLUMN')=1
                        AND HAS_PERMS_BY_NAME('dbo.ChiTietDieuTri','OBJECT','UPDATE','donGiaChot','COLUMN')=1
                        AND HAS_PERMS_BY_NAME('dbo.NhanVien','OBJECT','UPDATE','ngayNghiViec','COLUMN')=1
                        AND HAS_PERMS_BY_NAME('dbo.PhanBoCapPhat','OBJECT','INSERT')=1
                        AND HAS_PERMS_BY_NAME('dbo.TraNhaCungCap','OBJECT','INSERT')=1
                        AND HAS_PERMS_BY_NAME('dbo.ChiTietDanhGia','OBJECT','DELETE')=1
                        AND HAS_PERMS_BY_NAME('dbo.ThanhToan','OBJECT','INSERT')=1
                        THEN 1 ELSE 0 END
                    """);
            if (writable.intValue()!=1) throw new SQLException("Missing final integration SQL grants.");
        }
        System.out.println("PASS: V10-V14 and final integration grants on " + database);
    }
}
