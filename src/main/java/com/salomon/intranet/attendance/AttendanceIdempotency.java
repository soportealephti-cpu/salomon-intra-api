package com.salomon.intranet.attendance;

import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/** A reservation is committed or rolled back in the same transaction as the adjustment. */
final class AttendanceIdempotency {
    private final JdbcTemplate jdbc;
    AttendanceIdempotency(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    boolean alreadyApplied(String key, long actor, String action, Object input) {
        if (key == null) return false; // Existing clients remain compatible.
        UUID id;
        try {
            id = UUID.fromString(key);
            if (!id.toString().equals(key)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Identificador de operación inválido");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Attendance idempotency requires a transaction");
        String content = canonical(input);
        int inserted = jdbc.update("""
            INSERT INTO intra.attendance_idempotency(request_id, actor_id, operation, content)
            VALUES (?, ?, ?, ?) ON CONFLICT(request_id) DO NOTHING
            """, id, actor, action, content);
        if (inserted == 1) return false;
        var same = jdbc.queryForObject("""
            SELECT actor_id=? AND operation=? AND content=?
            FROM intra.attendance_idempotency WHERE request_id=?
            """, Boolean.class, actor, action, content, id);
        if (!Boolean.TRUE.equals(same))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El identificador ya corresponde a otro cambio");
        return true;
    }

    static String canonical(Object input) {
        if (input == null || !input.getClass().isRecord())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solicitud inválida");
        StringBuilder result = new StringBuilder();
        try {
            for (RecordComponent field : input.getClass().getRecordComponents()) {
                Object value = field.getAccessor().invoke(input);
                if (value == null) result.append("-1:");
                else {
                    String text = value.toString();
                    result.append(text.length()).append(':').append(text);
                }
                if (result.length() > 8192)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solicitud demasiado grande");
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot read attendance request", ex);
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(result.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
