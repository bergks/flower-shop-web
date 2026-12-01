package ru.mirea.flowershop.service;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import ru.mirea.flowershop.domain.AuditEvent;
import ru.mirea.flowershop.domain.UserAccount;
import ru.mirea.flowershop.filter.CorrelationIdFilter;
import ru.mirea.flowershop.repository.AuditEventRepository;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class AuditService {
    private final AuditEventRepository events;
    private final Clock clock;

    public AuditService(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    public void record(UserAccount actor, String eventType, String entityType, UUID entityId, String description) {
        var event = new AuditEvent();
        event.setUser(actor);
        event.setEventType(eventType);
        event.setEntityType(entityType);
        event.setEntityId(entityId);
        event.setDescription(description);
        event.setCorrelationId(MDC.get(CorrelationIdFilter.KEY));
        event.setCreatedAt(OffsetDateTime.now(clock));
        events.save(event);
    }
}
