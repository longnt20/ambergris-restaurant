package com.ambergris.ambergris;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ambergris.ambergris.exception.OracleConstraint;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class OracleConstraintTests {
    @Test
    void recognizesOnlyTheNamedUniqueConstraint() {
        var duplicate = new DataIntegrityViolationException("constraint", new SQLException(
                "ORA-00001: unique constraint (NHHS_USER.UQ_PAYMENT_TRANSACTION) violated", "23000", 1));
        assertTrue(OracleConstraint.unique(duplicate, "UQ_PAYMENT_TRANSACTION"));
        assertFalse(OracleConstraint.unique(duplicate, "UQ_BILL_SESSION"));
        assertFalse(OracleConstraint.unique(new DataIntegrityViolationException("check", new SQLException(
                "ORA-02290: check constraint (NHHS_USER.UQ_PAYMENT_TRANSACTION) violated", "23000", 2290)),
                "UQ_PAYMENT_TRANSACTION"));
    }
}
