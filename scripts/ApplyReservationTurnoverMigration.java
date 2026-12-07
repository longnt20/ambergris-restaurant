import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/** Applies and verifies the additive reservation turnover migration. */
class ApplyReservationTurnoverMigration {
    private static final Path SQL = Path.of("database", "2026-12-07-reservation-turnover.sql");

    public static void main(String[] args) throws Exception {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("DB_PASSWORD is required");
        String url = env("DB_URL", "jdbc:oracle:thin:@//localhost:1521/FREEPDB1");
        String username = env("DB_USER", "NHHS_USER");
        List<String> statements = Arrays.stream(Files.readString(SQL).split(";"))
                .map(String::trim).filter(value -> !value.isEmpty()).toList();
        if (statements.size() != 3) throw new IllegalStateException("Expected three migration statements");

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            if (count(statement, "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='RESTAURANT_TABLES' AND COLUMN_NAME='TURNOVER_STATUS'") == 0) {
                statement.execute(statements.get(0));
                System.out.println("Added RESTAURANT_TABLES.TURNOVER_STATUS");
            }
            if (count(statement, "SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE TABLE_NAME='RESTAURANT_TABLES' AND CONSTRAINT_NAME='CK_RESTAURANT_TABLE_TURNOVER'") == 0) {
                statement.execute(statements.get(1));
                System.out.println("Added CK_RESTAURANT_TABLE_TURNOVER");
            }
            if (count(statement, "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='SERVICE_SESSIONS' AND COLUMN_NAME='EXPECTED_END_TIME'") == 0) {
                statement.execute(statements.get(2));
                System.out.println("Added SERVICE_SESSIONS.EXPECTED_END_TIME");
            }
            if (count(statement, "SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE CONSTRAINT_NAME='CK_RESTAURANT_TABLE_TURNOVER' AND STATUS='ENABLED' AND VALIDATED='VALIDATED'") != 1)
                throw new IllegalStateException("Turnover constraint must be enabled and validated");
            if (count(statement, "SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TURNOVER_STATUS NOT IN ('READY','CLEANING') OR TURNOVER_STATUS IS NULL") != 0)
                throw new IllegalStateException("Invalid table turnover status");
            try (ResultSet column = statement.executeQuery("SELECT DATA_TYPE,DATA_LENGTH,NULLABLE FROM USER_TAB_COLUMNS WHERE TABLE_NAME='RESTAURANT_TABLES' AND COLUMN_NAME='TURNOVER_STATUS'")) {
                if (!column.next() || !"VARCHAR2".equals(column.getString(1)) || column.getInt(2) < 20 || !"N".equals(column.getString(3)))
                    throw new IllegalStateException("TURNOVER_STATUS does not match the expected definition");
            }
            try (ResultSet column = statement.executeQuery("SELECT DATA_TYPE FROM USER_TAB_COLUMNS WHERE TABLE_NAME='SERVICE_SESSIONS' AND COLUMN_NAME='EXPECTED_END_TIME'")) {
                if (!column.next() || !column.getString(1).startsWith("TIMESTAMP"))
                    throw new IllegalStateException("EXPECTED_END_TIME does not match the expected definition");
            }
            System.out.println("Reservation turnover migration verified in schema " + connection.getSchema());
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static long count(Statement statement, String sql) throws Exception {
        try (ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
