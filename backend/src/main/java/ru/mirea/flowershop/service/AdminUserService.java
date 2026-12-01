package ru.mirea.flowershop.service;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.Role;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.domain.UserAccount;
import ru.mirea.flowershop.dto.AdminDtos.*;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.RoleRepository;
import ru.mirea.flowershop.repository.UserAccountRepository;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class AdminUserService {
    private static final Set<String> SORT_FIELDS = Set.of("fullName", "email", "createdAt");

    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final AuthService auth;
    private final AuditService audit;

    public AdminUserService(UserAccountRepository users, RoleRepository roles, AuthService auth, AuditService audit) {
        this.users = users;
        this.roles = roles;
        this.auth = auth;
        this.audit = audit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageView<UserView> list(UserQuery query) {
        var pageable = AdminQueries.pageable(query.page(), query.size(), query.sort(), SORT_FIELDS);
        var page = AdminQueries.read(users, matching(query), pageable);
        if (page.isEmpty()) {
            return AdminQueries.view(page.map(AdminUserService::view));
        }
        // Fetch the roles only for this page. A collection fetch on the paged query would paginate in memory.
        var ids = page.getContent().stream().map(UserAccount::getId).toList();
        var withRoles = users.findAllWithRolesByIdIn(ids).stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        return AdminQueries.view(page.map(user -> view(withRoles.get(user.getId()))));
    }

    @Transactional(readOnly = true)
    public UserView get(UUID id) {
        return view(users.findById(id).orElseThrow(AdminUserService::missing));
    }

    public UserView create(CreateUser request, AuthPrincipal principal) {
        var actor = lockActor(principal);
        String email = normalizedEmail(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }
        var user = new UserAccount();
        user.setFullName(request.fullName().strip());
        user.setEmail(email);
        user.getRoles().addAll(resolveRoles(request.roles()));
        user.setActive(true);
        auth.assignTemporaryPassword(user, request.temporaryPassword());
        users.saveAndFlush(user);
        audit.record(actor, "CREATE", "USER_ACCOUNT", user.getId(), "User account created");
        return view(user);
    }

    public UserView update(UUID id, UpdateUser request, AuthPrincipal principal) {
        var actor = lockActor(principal);
        var user = lockUser(id);
        boolean remainsAdmin = request.active() && request.roles().contains(RoleName.ADMIN);
        auth.ensureActiveAdministratorRemains(user, remainsAdmin);
        if (actor.getId().equals(id) && !remainsAdmin) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_ADMIN_CHANGE", "Administrators cannot disable or demote themselves");
        }
        String name = request.fullName().strip();
        String email = normalizedEmail(request.email());
        boolean emailChanged = !user.getEmail().equals(email);
        boolean profileChanged = emailChanged || !user.getFullName().equals(name);
        boolean rolesChanged = !roleNames(user).equals(request.roles());
        boolean activeChanged = user.isActive() != request.active();
        if (emailChanged && users.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw duplicateEmail();
        }

        if (profileChanged) {
            user.setFullName(name);
            user.setEmail(email);
            audit.record(actor, "UPDATE", "USER_ACCOUNT", id, "User profile updated");
        }
        if (rolesChanged) {
            var assignedRoles = resolveRoles(request.roles());
            user.getRoles().clear();
            user.getRoles().addAll(assignedRoles);
            user.touch();
            audit.record(actor, "CHANGE_ROLES", "USER_ACCOUNT", id, "User roles changed");
        }
        if (activeChanged) {
            user.setActive(request.active());
            audit.record(actor, request.active() ? "ACTIVATE" : "DEACTIVATE", "USER_ACCOUNT", id,
                    request.active() ? "User account activated" : "User account deactivated");
        }
        if (emailChanged || rolesChanged || activeChanged) {
            auth.revokeSessions(id);
        }
        users.flush();
        return view(user);
    }

    public void resetPassword(UUID id, ResetPassword request, AuthPrincipal principal) {
        var actor = lockActor(principal);
        var user = lockUser(id);
        auth.assignTemporaryPassword(user, request.temporaryPassword());
        auth.revokeSessions(id);
        audit.record(actor, "RESET_PASSWORD", "USER_ACCOUNT", id, "Temporary password reset and all sessions revoked");
    }

    private UserAccount lockActor(AuthPrincipal principal) {
        auth.lockAccountAdministration();
        var invalidAccess = ApiException.unauthorized("INVALID_ACCESS", "Access token is no longer valid");
        var user = users.lockById(principal.identity().userId()).orElseThrow(() -> invalidAccess);
        var current = auth.authenticate(principal.identity()).orElseThrow(() -> invalidAccess);
        if (current.mustChangePassword() || !current.roles().contains(RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Administrator role is required");
        }
        return user;
    }

    private UserAccount lockUser(UUID id) {
        return users.lockById(id).orElseThrow(AdminUserService::missing);
    }

    private List<Role> resolveRoles(Set<RoleName> names) {
        var assigned = roles.findAllByNameIn(names);
        if (assigned.size() != names.size()) {
            throw AdminQueries.invalid("One or more roles are unavailable");
        }
        return assigned;
    }

    private static Set<RoleName> roleNames(UserAccount user) {
        return user.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
    }

    private static UserView view(UserAccount user) {
        var assigned = user.getRoles().stream().map(Role::getName).sorted().toList();
        return new UserView(user.getId(), user.getFullName(), user.getEmail(), assigned, user.isActive(),
                user.isMustChangePassword(), user.getCreatedAt(), user.getUpdatedAt());
    }

    private static Specification<UserAccount> matching(UserQuery query) {
        String pattern = AdminQueries.containsPattern(query.search());
        return (user, specification, cb) -> {
            var predicates = new ArrayList<Predicate>();
            if (pattern != null) {
                predicates.add(cb.or(cb.like(cb.lower(user.get("fullName")), pattern, AdminQueries.LIKE_ESCAPE),
                        cb.like(cb.lower(user.get("email")), pattern, AdminQueries.LIKE_ESCAPE)));
            }
            if (query.role() != null) {
                predicates.add(cb.equal(user.join("roles").get("name"), query.role()));
            }
            if (query.active() != null) {
                predicates.add(cb.equal(user.get("active"), query.active()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String normalizedEmail(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    private static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
    }

    private static ApiException duplicateEmail() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email already exists");
    }
}
