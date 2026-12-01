package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.mirea.flowershop.dto.AdminDtos.*;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.AdminAuditService;
import ru.mirea.flowershop.service.AdminUserService;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {
    private final AdminUserService users;
    private final AdminAuditService audit;

    public AdminController(AdminUserService users, AdminAuditService audit) {
        this.users = users;
        this.audit = audit;
    }

    @GetMapping("/users")
    public PageView<UserView> users(@Valid @ModelAttribute @ParameterObject UserQuery query) {
        return users.list(query);
    }

    @GetMapping("/users/{id}")
    public UserView user(@PathVariable UUID id) {
        return users.get(id);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@Valid @RequestBody CreateUser request, @AuthenticationPrincipal AuthPrincipal principal) {
        return users.create(request, principal);
    }

    @PutMapping("/users/{id}")
    public UserView update(@PathVariable UUID id, @Valid @RequestBody UpdateUser request,
                           @AuthenticationPrincipal AuthPrincipal principal) {
        return users.update(id, request, principal);
    }

    @PostMapping("/users/{id}/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPassword request,
                              @AuthenticationPrincipal AuthPrincipal principal) {
        users.resetPassword(id, request, principal);
    }

    @GetMapping("/audit")
    public PageView<AuditView> audit(@Valid @ModelAttribute @ParameterObject AuditQuery query) {
        return audit.list(query);
    }
}
