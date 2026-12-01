package ru.mirea.flowershop.service;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.AuditEvent;
import ru.mirea.flowershop.dto.AdminDtos.AuditQuery;
import ru.mirea.flowershop.dto.AdminDtos.AuditView;
import ru.mirea.flowershop.dto.AdminDtos.PageView;
import ru.mirea.flowershop.repository.AuditEventRepository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Set;

@Service
public class AdminAuditService {
    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "eventType", "entityType");
    private final AuditEventRepository events;

    public AdminAuditService(AuditEventRepository events) {
        this.events = events;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageView<AuditView> list(AuditQuery query) {
        if (query.dateFrom() != null && query.dateTo() != null && query.dateFrom().isAfter(query.dateTo())) {
            throw AdminQueries.invalid("dateFrom must not be later than dateTo");
        }
        var pageable = AdminQueries.pageable(query.page(), query.size(), query.sort(), SORT_FIELDS);
        var page = AdminQueries.read(events, matching(query), pageable);
        return AdminQueries.view(page.map(AdminAuditService::view));
    }

    private static Specification<AuditEvent> matching(AuditQuery query) {
        String pattern = AdminQueries.containsPattern(query.search());
        return (event, specification, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (pattern != null) {
                predicates.add(cb.like(cb.lower(event.get("description")), pattern, AdminQueries.LIKE_ESCAPE));
            }
            if (query.userId() != null) {
                predicates.add(cb.equal(event.get("user").get("id"), query.userId()));
            }
            if (query.eventType() != null && !query.eventType().isBlank()) {
                predicates.add(cb.equal(event.get("eventType"), query.eventType().strip()));
            }
            if (query.entityType() != null && !query.entityType().isBlank()) {
                predicates.add(cb.equal(event.get("entityType"), query.entityType().strip()));
            }
            if (query.entityId() != null) {
                predicates.add(cb.equal(event.get("entityId"), query.entityId()));
            }
            if (query.correlationId() != null && !query.correlationId().isBlank()) {
                predicates.add(cb.equal(event.get("correlationId"), query.correlationId().strip()));
            }
            if (query.dateFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(event.<OffsetDateTime>get("createdAt"), query.dateFrom()));
            }
            if (query.dateTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(event.<OffsetDateTime>get("createdAt"), query.dateTo()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static AuditView view(AuditEvent event) {
        var user = event.getUser();
        return new AuditView(event.getId(), user == null ? null : user.getId(),
                user == null ? null : user.getFullName(), user == null ? null : user.getEmail(),
                event.getEventType(), event.getEntityType(), event.getEntityId(), event.getDescription(),
                event.getCorrelationId(), event.getCreatedAt());
    }
}
