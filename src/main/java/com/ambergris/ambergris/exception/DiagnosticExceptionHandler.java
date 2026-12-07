package com.ambergris.ambergris.exception;

import com.ambergris.ambergris.controller.DatabaseTestController;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Profile("demo")
@RestControllerAdvice(assignableTypes = DatabaseTestController.class)
public class DiagnosticExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(DiagnosticExceptionHandler.class);

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> databaseFailure(DataAccessException ex) {
        log.error("Database diagnostic query failed", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("application", "Ambergris", "status", "error", "database", "Oracle"));
    }
}
