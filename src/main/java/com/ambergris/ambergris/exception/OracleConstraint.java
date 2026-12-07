package com.ambergris.ambergris.exception;

import java.sql.SQLException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;

/** Recognizes a named Oracle unique constraint without exposing the driver message to the UI. */
public final class OracleConstraint {
    private OracleConstraint() {}

    public static boolean unique(DataIntegrityViolationException failure, String name) {
        if (name == null || !name.matches("[A-Z][A-Z0-9_]*")) return false;
        Pattern constraint = Pattern.compile("(?<![A-Z0-9_])" + Pattern.quote(name) + "(?![A-Z0-9_])");
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                for (SQLException item = sql; item != null; item = item.getNextException()) {
                    if (item.getErrorCode() == 1 && item.getMessage() != null
                            && constraint.matcher(item.getMessage().toUpperCase(Locale.ROOT)).find()) return true;
                }
            }
        }
        return false;
    }
}
