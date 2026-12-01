package ru.mirea.flowershop.config;

import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.stereotype.Component;

import java.sql.SQLException;

/** Makes room for V6's status check while preserving the original check until V8. */
@Component
public class OrderStatusMigrationCallback implements Callback {
    private static final MigrationVersion V6 = MigrationVersion.fromVersion("6");

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.BEFORE_EACH_MIGRATE && context.getMigrationInfo() != null
                && V6.equals(context.getMigrationInfo().getVersion());
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public void handle(Event event, Context context) {
        try (var statement = context.getConnection().createStatement()) {
            statement.execute("""
                    DO $$
                    BEGIN
                        IF EXISTS (
                            SELECT 1 FROM pg_constraint
                            WHERE conrelid = 'orders'::regclass
                              AND conname = 'orders_status_check' AND contype = 'c'
                        ) THEN
                            ALTER TABLE orders RENAME CONSTRAINT orders_status_check TO orders_status_check_legacy;
                        END IF;
                    END $$;
                    """);
        } catch (SQLException ex) {
            throw new IllegalStateException("Could not prepare the legacy order status check for Flyway V6", ex);
        }
    }

    @Override
    public String getCallbackName() {
        return "prepare-order-status-check-for-v6";
    }
}
