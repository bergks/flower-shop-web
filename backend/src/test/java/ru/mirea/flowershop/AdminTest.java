package ru.mirea.flowershop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.mirea.flowershop.dto.AuthDtos.Login;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.service.AuthService;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_admin",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=false"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
class AdminTest {
    private static final String USERS = "/api/admin/users";
    private static final String AUDIT = "/api/admin/audit";
    private static final String ADMIN_EMAIL = "administrator@example.test";
    private static final String PASSWORD = "test-current-password";
    private static final String TEMPORARY = "test-temporary-password";
    private static final String CORRELATION = "admin-integration";
    private static final OffsetDateTime EVENT_TIME = OffsetDateTime.parse("2025-01-02T10:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired AuthService auth;
    @Autowired PasswordEncoder passwords;

    private UUID adminId;
    private AuthService.IssuedTokens admin;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void resetFixtures() {
        // These tables are in the isolated in-memory test database.
        jdbc.update("delete from audit_events");
        jdbc.update("delete from refresh_sessions");
        jdbc.update("delete from user_roles");
        jdbc.update("delete from user_accounts");
        adminId = account(ADMIN_EMAIL, "Administrator", true, "ADMIN");
        admin = login(ADMIN_EMAIL, PASSWORD);
    }

    @Test
    void createsUserWithHashedTemporaryPasswordAndRequiresChange() throws Exception {
        var result = json(write(post(USERS), admin, create("  New Staff  ", "Staff@Example.Test", "MANAGER"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value("staff@example.test"))
                .andExpect(jsonPath("$.fullName").value("New Staff")).andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.roles", contains("MANAGER"))));
        UUID id = UUID.fromString(result.path("id").asText());
        assertPublicUser(result);
        assertThat(passwords.matches(TEMPORARY, hash(id))).isTrue();
        assertThat(hash(id)).isNotEqualTo(TEMPORARY);
        assertThat(jdbc.queryForObject("select failed_login_attempts from user_accounts where id=?", Integer.class, id)).isZero();
        write(post(USERS), admin, create("Duplicate", "STAFF@example.test", "VIEWER"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"));
        assertPublicUser(json(send(get(USERS + "/" + id), admin).andExpect(status().isOk())));

        var temporarySession = login("staff@example.test", TEMPORARY);
        send(get("/api/orders"), temporarySession).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        write(post("/api/auth/change-password"), temporarySession,
                Map.of("currentPassword", TEMPORARY, "newPassword", PASSWORD)).andExpect(status().isNoContent());
        send(get("/api/orders"), temporarySession).andExpect(status().isUnauthorized());
        send(get("/api/orders"), login("staff@example.test", PASSWORD)).andExpect(status().isOk());
        assertAudit(id, "CREATE");
    }

    @Test
    void updatesProfileRolesAndActivationAndRevokesSessions() throws Exception {
        UUID id = account("other-admin@example.test", "Other admin", true, "ADMIN");
        var original = login("other-admin@example.test", PASSWORD);
        send(get(USERS), original).andExpect(status().isOk());
        write(put(USERS + "/" + id), admin, update("Other admin", "ADMINISTRATOR@example.test", true, "ADMIN"))
                .andExpect(status().isConflict());
        write(put(USERS + "/" + id), admin, update("Updated name", "NEW@example.test", true, "MANAGER", "VIEWER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Updated name"))
                .andExpect(jsonPath("$.email").value("new@example.test"))
                .andExpect(jsonPath("$.roles", contains("VIEWER", "MANAGER")));
        assertRevoked(original);
        var downgraded = login("new@example.test", PASSWORD);
        send(get(USERS), downgraded).andExpect(status().isForbidden());
        write(put(USERS + "/" + id), admin, update("Updated name", "new@example.test", false, "MANAGER", "VIEWER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        assertRevoked(downgraded);
        assertThatThrownBy(() -> login("new@example.test", PASSWORD))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code()).isEqualTo("INVALID_CREDENTIALS"));
        write(put(USERS + "/" + id), admin, update("Updated name", "new@example.test", true, "MANAGER", "VIEWER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        send(get("/api/orders"), login("new@example.test", PASSWORD)).andExpect(status().isOk());
        for (String event : List.of("UPDATE", "CHANGE_ROLES", "DEACTIVATE", "ACTIVATE")) {
            assertAudit(id, event);
        }
    }

    @Test
    void refusesChangesToTheLastAdministratorAndSelfDemotionOrDeactivation() throws Exception {
        write(put(USERS + "/" + adminId), admin, update("Administrator", ADMIN_EMAIL, false, "ADMIN"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LAST_ACTIVE_ADMIN"));
        write(put(USERS + "/" + adminId), admin, update("Administrator", ADMIN_EMAIL, true, "VIEWER"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LAST_ACTIVE_ADMIN"));
        account("spare@example.test", "Spare admin", true, "ADMIN");
        write(put(USERS + "/" + adminId), admin, update("Administrator", ADMIN_EMAIL, false, "ADMIN"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SELF_ADMIN_CHANGE"));
        write(put(USERS + "/" + adminId), admin, update("Administrator", ADMIN_EMAIL, true, "VIEWER"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SELF_ADMIN_CHANGE"));
    }

    @Test
    void concurrentMutualDemotionsLeaveOneAdministrator() throws Exception {
        var otherId = account("peer@example.test", "Peer Admin", true, "ADMIN");
        var peer = login("peer@example.test", PASSWORD);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return write(put(USERS + "/" + otherId), admin, update("Peer Admin", "peer@example.test", true, "VIEWER"))
                        .andReturn().getResponse().getStatus();
            });
            var second = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return write(put(USERS + "/" + adminId), peer, update("Administrator", ADMIN_EMAIL, true, "VIEWER"))
                        .andReturn().getResponse().getStatus();
            });
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 401);
        }
        assertThat(jdbc.queryForObject("""
                select count(*) from user_accounts u join user_roles ur on ur.user_id=u.id
                join roles r on ur.role_id=r.id where u.active=true and r.name='ADMIN'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    void resetsPasswordUnlocksAccountAndRevokesAllSessions() throws Exception {
        UUID id = account("locked@example.test", "Locked user", true, "MANAGER");
        var first = login("locked@example.test", PASSWORD);
        var second = login("locked@example.test", PASSWORD);
        jdbc.update("update user_accounts set failed_login_attempts=5, locked_until=? where id=?",
                OffsetDateTime.now().plusMinutes(15), id);
        write(post(USERS + "/" + id + "/reset-password"), admin, Map.of("temporaryPassword", TEMPORARY))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(passwords.matches(TEMPORARY, hash(id))).isTrue();
        assertThat(jdbc.queryForObject("select locked_until from user_accounts where id=?", OffsetDateTime.class, id)).isNull();
        assertThat(jdbc.queryForObject("select failed_login_attempts from user_accounts where id=?", Integer.class, id)).isZero();
        assertRevoked(first);
        assertRevoked(second);
        assertThatThrownBy(() -> login("locked@example.test", PASSWORD)).isInstanceOf(ApiException.class);
        send(get("/api/orders"), login("locked@example.test", TEMPORARY)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        assertAudit(id, "RESET_PASSWORD");
    }

    @Test
    void pagesUsersAndCombinesLiteralNameOrEmailSearchWithRoleAndActiveFilters() throws Exception {
        account("b@example.test", "Иван 100%_!", true, "VIEWER", "MANAGER");
        account("a@example.test", "Иван 100%_!", true, "VIEWER");
        account("c@example.test", "Иван 100%_!", false, "VIEWER");
        account("d@example.test", "Иван 100ABC!", true, "VIEWER");
        account("e@example.test", "Иван 100%_!", true, "MANAGER");
        send(get(USERS).param("search", " ИВАН 100%_! ").param("role", "VIEWER").param("active", "true")
                        .param("sort", "email,asc").param("page", "1").param("size", "1"), admin)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.content[0].email").value("b@example.test"))
                .andExpect(jsonPath("$.content[0].roles", contains("VIEWER", "MANAGER")));
        send(get(USERS).param("search", "B@EXAMPLE"), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20)).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void filtersAuditWithInclusiveOffsetsAndShowsHistoryWithoutRelatedRows() throws Exception {
        var actor = account("disabled@example.test", "Former staff", false, "MANAGER");
        UUID deletedOrder = UUID.randomUUID();
        auditEvent(new UUID(0, 1), actor, deletedOrder, "PERMANENT_DELETE", "ORDER", "Deleted 100%_!", "historical", EVENT_TIME);
        auditEvent(new UUID(0, 2), actor, deletedOrder, "PERMANENT_DELETE", "ORDER", "Deleted 100%_!", "historical", EVENT_TIME);
        auditEvent(new UUID(0, 3), actor, deletedOrder, "PERMANENT_DELETE", "ORDER", "Deleted 100abc!", "historical", EVENT_TIME);
        auditEvent(new UUID(0, 4), null, null, "LOGIN_FAILED", "USER_ACCOUNT", "Unknown user", "anonymous", EVENT_TIME);
        send(get(AUDIT).param("search", "DELETED 100%_!").param("userId", actor.toString())
                        .param("eventType", "PERMANENT_DELETE").param("entityType", "ORDER")
                        .param("entityId", deletedOrder.toString()).param("correlationId", "historical")
                        .param("dateFrom", "2025-01-02T13:00:00+03:00").param("dateTo", "2025-01-02T10:00:00Z")
                        .param("sort", "createdAt,desc").param("page", "1").param("size", "1"), admin)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(new UUID(0, 2).toString()))
                .andExpect(jsonPath("$.content[0].userId").value(actor.toString()))
                .andExpect(jsonPath("$.content[0].userEmail").value("disabled@example.test"))
                .andExpect(jsonPath("$.content[0].userFullName").value("Former staff"))
                .andExpect(jsonPath("$.content[0].entityId").value(deletedOrder.toString()));
        send(get(AUDIT).param("correlationId", "anonymous"), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].userId").value(nullValue()))
                .andExpect(jsonPath("$.content[0].entityId").value(nullValue()))
                .andExpect(jsonPath("$.content[0].eventType").value("LOGIN_FAILED"));
    }

    @Test
    void rejectsInvalidInputsAndAdministrativeRequestsFromOtherRoles() throws Exception {
        for (String role : List.of("VIEWER", "MANAGER")) {
            String email = role.toLowerCase(java.util.Locale.ROOT) + "@example.test";
            var user = account(email, role, true, role);
            var tokens = login(email, PASSWORD);
            for (var request : List.of(get(USERS), get(USERS + "/" + user), post(USERS), put(USERS + "/" + user),
                    post(USERS + "/" + user + "/reset-password"), get(AUDIT))) {
                send(request, tokens).andExpect(status().isForbidden());
            }
        }
        mvc.perform(get(AUDIT)).andExpect(status().isUnauthorized());
        mvc.perform(post(USERS)).andExpect(status().isUnauthorized());
        send(get(USERS).param("role", "SUPERADMIN"), admin).andExpect(status().isBadRequest());
        send(get(USERS).param("sort", "passwordHash,asc"), admin).andExpect(status().isBadRequest());
        send(get(USERS).param("page", "-1"), admin).andExpect(status().isBadRequest());
        send(get(USERS).param("size", "101"), admin).andExpect(status().isBadRequest());
        send(get(AUDIT).param("sort", "createdAt,invalid"), admin).andExpect(status().isBadRequest());
        send(get(AUDIT).param("dateFrom", "2025-01-02T10:00:00"), admin).andExpect(status().isBadRequest());
        send(get(AUDIT).param("dateFrom", "2025-01-02T10:00:00Z").param("dateTo", "2025-01-01T10:00:00Z"), admin)
                .andExpect(status().isBadRequest());
        write(post(USERS), admin, create("Name", "new@example.test", "SUPERADMIN")).andExpect(status().isBadRequest());
        write(post(USERS), admin, create("Name", "new@example.test")).andExpect(status().isBadRequest());
        write(post(USERS), admin, Map.of("fullName", "Name", "email", "new@example.test", "roles", List.of("VIEWER"),
                        "temporaryPassword", "я".repeat(37))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
        send(get(USERS + "/" + UUID.randomUUID()), admin).andExpect(status().isNotFound());
    }

    @Test
    void rollsBackCreationWhenAuditFails() throws Exception {
        jdbc.execute("alter table audit_events add constraint admin_test_audit check (correlation_id <> 'admin-integration')");
        try {
            write(post(USERS), admin, create("Should roll back", "rollback@example.test", "VIEWER"))
                    .andExpect(status().isConflict());
            assertThat(jdbc.queryForObject("select count(*) from user_accounts where email='rollback@example.test'", Integer.class))
                    .isZero();
        } finally {
            jdbc.execute("alter table audit_events drop constraint admin_test_audit");
        }
    }

    private UUID account(String email, String name, boolean active, String... roles) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into user_accounts (id, email, full_name, password_hash, active, must_change_password,
                    failed_login_attempts, created_at, updated_at)
                values (?, ?, ?, ?, ?, false, 0, current_timestamp, current_timestamp)
                """, id, email, name, passwords.encode(PASSWORD), active);
        for (String role : roles) {
            jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where name=?", id, role);
        }
        return id;
    }

    private void auditEvent(UUID id, UUID user, UUID entity, String eventType, String entityType, String description,
                            String correlationId, OffsetDateTime timestamp) {
        jdbc.update("""
                insert into audit_events (id, user_id, entity_id, event_type, entity_type, description, correlation_id, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, user, entity, eventType, entityType, description, correlationId, timestamp);
    }

    private void assertAudit(UUID target, String event) {
        assertThat(jdbc.queryForList("""
                select description from audit_events where user_id=? and entity_id=? and entity_type='USER_ACCOUNT'
                and event_type=? and correlation_id=?
                """, String.class, adminId, target, event, CORRELATION)).hasSize(1)
                .allSatisfy(description -> assertThat(description).doesNotContain(TEMPORARY, PASSWORD));
    }

    private void assertRevoked(AuthService.IssuedTokens tokens) throws Exception {
        send(get("/api/auth/me"), tokens).andExpect(status().isUnauthorized());
        assertThatThrownBy(() -> auth.refresh(tokens.refreshToken()))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.code()).isEqualTo("INVALID_REFRESH"));
    }

    private static void assertPublicUser(JsonNode user) {
        assertThat(user.has("passwordHash") || user.has("temporaryPassword") || user.has("refreshToken")).isFalse();
    }

    private String hash(UUID id) {
        return jdbc.queryForObject("select password_hash from user_accounts where id=?", String.class, id);
    }

    private AuthService.IssuedTokens login(String email, String password) {
        return auth.login(new Login(email, password));
    }

    private ResultActions write(MockHttpServletRequestBuilder request, AuthService.IssuedTokens tokens, Object value) throws Exception {
        return send(request.contentType(APPLICATION_JSON).content(json.writeValueAsBytes(value)), tokens);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, AuthService.IssuedTokens tokens) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + tokens.response().accessToken())
                .header("X-Correlation-ID", CORRELATION));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static Map<String, Object> create(String name, String email, String... roles) {
        return Map.of("fullName", name, "email", email, "temporaryPassword", TEMPORARY, "roles", List.of(roles));
    }

    private static Map<String, Object> update(String name, String email, boolean active, String... roles) {
        return Map.of("fullName", name, "email", email, "active", active, "roles", List.of(roles));
    }
}
