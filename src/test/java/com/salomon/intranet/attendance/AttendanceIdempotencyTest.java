package com.salomon.intranet.attendance;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AttendanceIdempotencyTest {
    record Input(String field, String reason) {}

    @Test
    void reservationsAreAtomicAndRejectChangedRequests() throws Exception {
        try (var pg = EmbeddedPostgres.start(); var executor = Executors.newFixedThreadPool(2)) {
            var source = pg.getPostgresDatabase();
            var jdbc = new JdbcTemplate(source);
            jdbc.execute("CREATE SCHEMA intra");
            jdbc.execute("CREATE TABLE intra.attendance_idempotency (request_id uuid PRIMARY KEY, actor_id bigint NOT NULL, operation text NOT NULL, content text NOT NULL)");
            jdbc.execute("CREATE TABLE intra.test_changes (id integer NOT NULL)");
            var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
            var service = new AttendanceIdempotency(jdbc);
            String key = UUID.randomUUID().toString();
            var first = executor.submit(() -> tx.execute(status -> {
                assertFalse(service.alreadyApplied(key, 1, "adjustments", new Input("ENTRY", "Prueba")));
                jdbc.update("INSERT INTO intra.test_changes VALUES (1)");
                return true;
            }));
            assertTrue(first.get(10, TimeUnit.SECONDS));
            assertEquals(Boolean.TRUE, tx.execute(status -> service.alreadyApplied(key, 1, "adjustments", new Input("ENTRY", "Prueba"))));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM intra.test_changes", Integer.class));
            assertThrows(ResponseStatusException.class, () -> tx.execute(status -> service.alreadyApplied(key, 1, "adjustments", new Input("EXIT", "Prueba"))));
            assertThrows(ResponseStatusException.class, () -> tx.execute(status -> service.alreadyApplied(key, 2, "adjustments", new Input("ENTRY", "Prueba"))));
            String rollbackKey = UUID.randomUUID().toString();
            tx.executeWithoutResult(status -> {
                assertFalse(service.alreadyApplied(rollbackKey, 1, "adjustments", new Input("ENTRY", "Rollback")));
                status.setRollbackOnly();
            });
            assertEquals(Boolean.FALSE, tx.execute(status -> service.alreadyApplied(rollbackKey, 1, "adjustments", new Input("ENTRY", "Rollback"))));
            String concurrentKey = UUID.randomUUID().toString();
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var writer = executor.submit(() -> tx.execute(status -> {
                boolean duplicate = service.alreadyApplied(concurrentKey, 1, "adjustments", new Input("ENTRY", "Concurrent"));
                entered.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                if (!duplicate) jdbc.update("INSERT INTO intra.test_changes VALUES (2)");
                return duplicate;
            }));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            var retry = executor.submit(() -> tx.execute(status -> {
                boolean duplicate = service.alreadyApplied(concurrentKey, 1, "adjustments", new Input("ENTRY", "Concurrent"));
                if (!duplicate) jdbc.update("INSERT INTO intra.test_changes VALUES (2)");
                return duplicate;
            }));
            release.countDown();
            assertFalse(writer.get(10, TimeUnit.SECONDS));
            assertTrue(retry.get(10, TimeUnit.SECONDS));
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM intra.test_changes WHERE id=2", Integer.class));
        }
    }
}
