import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** Adds an optional image URL to the existing Oracle menu table. */
class ApplyMenuItemImageMigration {
    private static final Path SQL = Path.of("database", "2026-12-07-menu-item-image.sql");

    public static void main(String[] args) throws Exception {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("DB_PASSWORD is required");
        String url = env("DB_URL", "jdbc:oracle:thin:@//localhost:1521/FREEPDB1");
        String username = env("DB_USER", "NHHS_USER");

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            if (!hasImageColumn(statement)) {
                statement.execute(Files.readString(SQL).trim().replaceFirst(";\\s*$", ""));
                System.out.println("Added MENU_ITEMS.IMAGE_URL");
            } else {
                System.out.println("MENU_ITEMS.IMAGE_URL already exists");
            }
            try (ResultSet column = statement.executeQuery(
                    "SELECT DATA_TYPE,CHAR_LENGTH,NULLABLE FROM USER_TAB_COLUMNS "
                            + "WHERE TABLE_NAME='MENU_ITEMS' AND COLUMN_NAME='IMAGE_URL'")) {
                if (!column.next() || !"VARCHAR2".equals(column.getString(1))
                        || column.getInt(2) < 500 || !"Y".equals(column.getString(3))) {
                    throw new IllegalStateException("MENU_ITEMS.IMAGE_URL does not match the expected definition");
                }
            }
            System.out.println("Menu image column verified in schema " + connection.getSchema());
        }
    }

    private static boolean hasImageColumn(Statement statement) throws Exception {
        try (ResultSet rows = statement.executeQuery(
                "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='MENU_ITEMS' AND COLUMN_NAME='IMAGE_URL'")) {
            rows.next();
            return rows.getLong(1) > 0;
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
