import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/** Applies the additive table shape migration to the configured Oracle schema. */
class ApplyTableShapeMigration {
    private static final Path SQL = Path.of("database", "2026-12-06-table-shape.sql");

    public static void main(String[] args) throws Exception {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("DB_PASSWORD is required");
        String url = env("DB_URL", "jdbc:oracle:thin:@//localhost:1521/FREEPDB1");
        String username = env("DB_USER", "NHHS_USER");
        List<String> statements = Arrays.stream(Files.readString(SQL).split(";"))
                .map(String::trim).filter(value -> !value.isEmpty()).toList();
        if (statements.size() != 2) throw new IllegalStateException("Expected two migration statements");

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            if (count(statement, "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='RESTAURANT_TABLES' AND COLUMN_NAME='TABLE_SHAPE'") == 0) {
                statement.execute(statements.get(0));
                System.out.println("Added RESTAURANT_TABLES.TABLE_SHAPE with ROUND default");
            }
            if (count(statement, "SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE TABLE_NAME='RESTAURANT_TABLES' AND CONSTRAINT_NAME='CK_RESTAURANT_TABLE_SHAPE'") == 0) {
                statement.execute(statements.get(1));
                System.out.println("Added CK_RESTAURANT_TABLE_SHAPE");
            }
            if (count(statement, "SELECT COUNT(*) FROM USER_CONSTRAINTS WHERE TABLE_NAME='RESTAURANT_TABLES' AND CONSTRAINT_NAME='CK_RESTAURANT_TABLE_SHAPE' AND STATUS='ENABLED' AND VALIDATED='VALIDATED'") != 1)
                throw new IllegalStateException("CK_RESTAURANT_TABLE_SHAPE must be enabled and validated");
            try (ResultSet column = statement.executeQuery("SELECT DATA_TYPE,DATA_LENGTH,NULLABLE FROM USER_TAB_COLUMNS WHERE TABLE_NAME='RESTAURANT_TABLES' AND COLUMN_NAME='TABLE_SHAPE'")) {
                if (!column.next() || !"VARCHAR2".equals(column.getString(1)) || column.getInt(2) < 20 || !"N".equals(column.getString(3)))
                    throw new IllegalStateException("TABLE_SHAPE column does not match the expected definition");
            }
            if (count(statement, "SELECT COUNT(*) FROM RESTAURANT_TABLES WHERE TABLE_SHAPE IS NULL OR TABLE_SHAPE NOT IN ('ROUND','RECTANGULAR')") != 0)
                throw new IllegalStateException("TABLE_SHAPE contains unsupported values");
            try (ResultSet rows = statement.executeQuery("SELECT TABLE_SHAPE,COUNT(*) FROM RESTAURANT_TABLES GROUP BY TABLE_SHAPE ORDER BY TABLE_SHAPE")) {
                while (rows.next()) System.out.println(rows.getString(1) + ": " + rows.getLong(2) + " tables");
            }
            System.out.println("Table shape migration verified in schema " + connection.getSchema());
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
