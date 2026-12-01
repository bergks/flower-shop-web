package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.mirea.flowershop.dto.OrderNoteDtos.View;
import ru.mirea.flowershop.dto.OrderNoteDtos.Write;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.OrderNoteService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders/{id}/notes")
@SecurityRequirement(name = "bearerAuth")
public class OrderNoteController {
    private final OrderNoteService notes;

    public OrderNoteController(OrderNoteService notes) {
        this.notes = notes;
    }

    @GetMapping
    public List<View> list(@PathVariable UUID id) {
        return notes.list(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public View create(@PathVariable UUID id, @Valid @RequestBody Write request,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        return notes.create(id, request, principal);
    }

    @PutMapping("/{noteId}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public View update(@PathVariable UUID id, @PathVariable UUID noteId, @Valid @RequestBody Write request,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        return notes.update(id, noteId, request, principal);
    }

    @DeleteMapping("/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void delete(@PathVariable UUID id, @PathVariable UUID noteId,
                       @AuthenticationPrincipal AuthPrincipal principal) {
        notes.delete(id, noteId, principal);
    }
}
