package ru.mirea.flowershop.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.Order;
import ru.mirea.flowershop.domain.OrderNote;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.OrderNoteDtos.View;
import ru.mirea.flowershop.dto.OrderNoteDtos.Write;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.OrderNoteRepository;
import ru.mirea.flowershop.repository.OrderRepository;
import ru.mirea.flowershop.repository.UserAccountRepository;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrderNoteService {
    private final OrderRepository orders;
    private final OrderNoteRepository notes;
    private final UserAccountRepository users;
    private final AuditService audit;
    private final Clock clock;

    public OrderNoteService(OrderRepository orders, OrderNoteRepository notes, UserAccountRepository users,
                            AuditService audit, Clock clock) {
        this.orders = orders;
        this.notes = notes;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<View> list(UUID orderId) {
        if (!orders.existsById(orderId)) {
            throw CatalogService.missing("Order");
        }
        return notes.findAllByOrderIdOrderByPinnedDescCreatedAtDescIdAsc(orderId).stream()
                .map(OrderNoteService::view).toList();
    }

    public View create(UUID orderId, Write request, AuthPrincipal principal) {
        var order = lockOrder(orderId);
        requireWritable(order);
        var note = new OrderNote();
        note.setOrder(order);
        note.setAuthor(users.getReferenceById(principal.identity().userId()));
        apply(note, request);
        note.setCreatedAt(note.getUpdatedAt());
        notes.save(note);
        record(principal, note, "CREATE", "Order note created");
        return view(note);
    }

    public View update(UUID orderId, UUID noteId, Write request, AuthPrincipal principal) {
        var note = findForWrite(orderId, noteId, principal);
        apply(note, request);
        record(principal, note, "UPDATE", "Order note updated");
        return view(note);
    }

    public void delete(UUID orderId, UUID noteId, AuthPrincipal principal) {
        var note = findForWrite(orderId, noteId, principal);
        notes.delete(note);
        record(principal, note, "DELETE", "Order note deleted");
    }

    private OrderNote findForWrite(UUID orderId, UUID noteId, AuthPrincipal principal) {
        var order = lockOrder(orderId);
        var note = notes.findByIdAndOrderId(noteId, orderId).orElseThrow(() -> CatalogService.missing("Order note"));
        requireWritable(order);
        if (!note.getAuthor().getId().equals(principal.identity().userId())
                && !principal.user().roles().contains(RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the author or an administrator can edit this note");
        }
        return note;
    }

    // The parent row lock serializes note writes with archival and deletion.
    private Order lockOrder(UUID orderId) {
        return orders.findLockedById(orderId).orElseThrow(() -> CatalogService.missing("Order"));
    }

    private static void requireWritable(Order order) {
        if (order.isArchived()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_RULE_VIOLATION", "Archived order notes are read-only");
        }
    }

    private void apply(OrderNote note, Write request) {
        note.setContent(request.content());
        note.setPinned(request.pinned());
        note.setUpdatedAt(OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
    }

    private void record(AuthPrincipal principal, OrderNote note, String action, String description) {
        audit.record(users.getReferenceById(principal.identity().userId()), action, "ORDER_NOTE", note.getId(), description);
    }

    private static View view(OrderNote note) {
        return new View(note.getId(), note.getOrder().getId(), note.getAuthor().getId(), note.getContent(),
                note.isPinned(), note.getCreatedAt(), note.getUpdatedAt(), note.getAuthor().getFullName());
    }
}
