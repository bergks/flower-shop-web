package ru.mirea.flowershop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.mirea.flowershop.config.AdminBootstrap;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.domain.UserAccount;
import ru.mirea.flowershop.repository.UserAccountRepository;
import ru.mirea.flowershop.security.AuthCookies;
import ru.mirea.flowershop.service.AuthService;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_auth",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=true",
        "app.bootstrap-admin.email=Initial.Admin@example.test",
        "app.bootstrap-admin.name=Initial Admin"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
@Import(FlowerShopApplicationTest.RoleEndpoints.class)
class FlowerShopApplicationTest {
    private static final String ADMIN_EMAIL = "initial.admin@example.test";
    private static final String ADMIN_TEMP_PASSWORD = UUID.randomUUID().toString();
    private static final String PASSWORD = "test-password-only";
    private static final String NEW_PASSWORD = "another-test-password";
    private static final String CORRELATION = "auth-flow-test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired UserAccountRepository users;
    @Autowired AuthService auth;
    @Autowired AdminBootstrap bootstrap;
    @Autowired ApplicationArguments applicationArguments;

    private Csrf csrf;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
        registry.add("app.bootstrap-admin.password", () -> ADMIN_TEMP_PASSWORD);
    }

    @BeforeEach
    void prepareCsrf() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        var body = body(result);
        var cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        csrf = new Csrf(cookie, body.get("headerName").asText(), body.get("token").asText());
    }

    @Test
    void nativeSessionUsesJsonAndRotatesRefreshWithoutCookies() throws Exception {
        String email = createUser(RoleName.VIEWER, false).getEmail();
        var credentials = json.writeValueAsString(Map.of("email", email, "password", PASSWORD));
        mvc.perform(post("/api/auth/login").header("X-Client-Type", "NATIVE")
                        .contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/native/login").contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/auth/native/login").header("X-Client-Type", "NATIVE")
                        .header(HttpHeaders.COOKIE, "browser=session")
                        .contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/auth/native/login").header("X-Client-Type", "NATIVE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "incorrect-test-password"))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        var login = body(mvc.perform(post("/api/auth/native/login").header("X-Client-Type", "NATIVE")
                        .contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk()).andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store")).andReturn());
        String access = login.get("accessToken").asText();
        String previous = login.get("refreshToken").asText();
        mvc.perform(bearer(get("/api/auth/me"), access)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        var refresh = body(mvc.perform(nativeToken("refresh", previous)).andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE)).andReturn());
        String rotated = refresh.get("refreshToken").asText();
        assertThat(rotated).isNotEqualTo(previous);
        mvc.perform(nativeToken("refresh", previous)).andExpect(status().isUnauthorized());
        mvc.perform(nativeToken("logout", rotated)).andExpect(status().isNoContent());
        mvc.perform(bearer(get("/api/auth/me"), refresh.get("accessToken").asText()))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder nativeToken(String operation, String token) throws Exception {
        return post("/api/auth/native/" + operation).header("X-Client-Type", "NATIVE")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("refreshToken", token)));
    }

    @Test
    void healthAndErrorResponses() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(header().exists("X-Correlation-ID"));
        mvc.perform(csr(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"invalid\",\"password\":\"\"}").header("X-Correlation-ID", CORRELATION))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.correlationId").value(CORRELATION))
                .andExpect(header().string("X-Correlation-ID", CORRELATION))
                .andExpect(jsonPath("$.trace").doesNotExist());
        mvc.perform(csr(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        String token = login(createUser(RoleName.VIEWER, false), PASSWORD).get("accessToken").asText();
        mvc.perform(bearer(get("/api/missing"), token)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(bearer(get("/api/test-roles/conflict"), token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void servesSpaRoutesWithoutOpeningApiOrInfrastructure() throws Exception {
        for (String route : List.of("/login", "/orders/new", "/orders/" + UUID.randomUUID(), "/admin/audit/", "/unknown/page")) {
            mvc.perform(get(route).accept(MediaType.TEXT_HTML)).andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("SPA test entry point")));
        }
        mvc.perform(get("/assets/missing.js").accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
        for (String route : List.of("/swagger-ui.html", "/swagger-ui/index.html")) {
            mvc.perform(get(route).accept(MediaType.TEXT_HTML)).andExpect(status().isFound())
                    .andExpect(redirectedUrl("/login?swagger=1"));
        }
        mvc.perform(get("/swagger-ui/swagger-ui.css").accept(MediaType.TEXT_HTML)).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs/swagger-config").accept(MediaType.TEXT_HTML)).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/does-not-exist").accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        String token = login(createUser(RoleName.VIEWER, false), PASSWORD).get("accessToken").asText();
        mvc.perform(bearer(get("/api/does-not-exist").accept(MediaType.TEXT_HTML), token))
                .andExpect(status().isNotFound()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void loginRefreshAndLogoutRequireCsrf() throws Exception {
        for (String endpoint : List.of("login", "refresh", "logout")) {
            mvc.perform(post("/api/auth/" + endpoint).cookie(csrf.cookie()))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_REJECTED"));
        }
        mvc.perform(post("/api/auth/refresh").cookie(csrf.cookie()).header(csrf.headerName(), "wrong"))
                .andExpect(status().isForbidden());
    }

    @Test
    void locksAfterFiveFailuresForFifteenMinutesAndAuditsRejection() throws Exception {
        var user = createUser(RoleName.VIEWER, false);
        var start = OffsetDateTime.now();
        for (int attempt = 0; attempt < 5; attempt++) {
            mvc.perform(loginRequest(user, "wrong-password").header("X-Correlation-ID", CORRELATION))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
        mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isUnauthorized());
        mvc.perform(loginRequest("unknown@example.test", PASSWORD)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        var locked = users.findById(user.getId()).orElseThrow();
        assertThat(locked.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(locked.getLockedUntil()).isBetween(start.plusMinutes(15), OffsetDateTime.now().plusMinutes(15));
        assertThat(jdbc.queryForObject("select count(*) from audit_events where user_id=? and event_type=? and correlation_id=?",
                Integer.class, user.getId(), "LOGIN_FAILED", CORRELATION)).isEqualTo(5);
        jdbc.update("update user_accounts set locked_until = ? where id = ?", start.minusSeconds(1), user.getId());
        login(user, PASSWORD);
        var unlocked = users.findById(user.getId()).orElseThrow();
        assertThat(unlocked.getFailedLoginAttempts()).isZero();
        assertThat(unlocked.getLockedUntil()).isNull();
    }

    @Test
    void refreshRotatesHashedTokenAndLogoutRevokesAccess() throws Exception {
        var user = createUser(RoleName.VIEWER, false);
        var signedIn = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        var firstCookie = refreshCookie(signedIn);
        assertThat(signedIn.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .anySatisfy(header -> assertThat(header).startsWith(AuthCookies.REFRESH + "=")
                        .contains("Max-Age=1209600", "HttpOnly", "SameSite=Strict", "Path=/api/auth")
                        .doesNotContain("; Secure"));
        assertThat(body(signedIn).get("expiresIn").asInt()).isEqualTo(900);
        var hash = jdbc.queryForObject("select token_hash from refresh_sessions where user_id=?", String.class, user.getId());
        assertThat(hash).isNotEqualTo(firstCookie.getValue()).hasSize(44);

        var refreshed = mvc.perform(csr(post("/api/auth/refresh")).cookie(firstCookie))
                .andExpect(status().isOk()).andReturn();
        var newCookie = refreshCookie(refreshed);
        assertThat(newCookie.getValue()).isNotEqualTo(firstCookie.getValue());
        mvc.perform(csr(post("/api/auth/refresh")).cookie(firstCookie))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_REFRESH"));
        mvc.perform(csr(post("/api/auth/logout")).cookie(newCookie)).andExpect(status().isNoContent());
        mvc.perform(csr(post("/api/auth/logout")).cookie(newCookie)).andExpect(status().isNoContent());
        mvc.perform(csr(post("/api/auth/refresh")).cookie(newCookie)).andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/auth/me"), body(refreshed).get("accessToken").asText()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredSessionIsRejected() throws Exception {
        var user = createUser(RoleName.VIEWER, false);
        var signedIn = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        var now = OffsetDateTime.now();
        jdbc.update("update refresh_sessions set created_at=?, expires_at=? where user_id=?",
                now.minusDays(15), now.minusDays(1), user.getId());
        mvc.perform(csr(post("/api/auth/refresh")).cookie(refreshCookie(signedIn)))
                .andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/auth/me"), body(signedIn).get("accessToken").asText()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void temporaryPasswordRestrictsAccessAndChangingItRevokesEverySession() throws Exception {
        var user = createUser(RoleName.ADMIN, true);
        var first = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        var second = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        String token = body(first).get("accessToken").asText();
        mvc.perform(bearer(get("/api/auth/me"), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(bearer(get("/api/test-roles/viewer"), token)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mvc.perform(bearer(get("/v3/api-docs"), token)).andExpect(status().isForbidden());
        mvc.perform(changePassword(token, "bad-password", NEW_PASSWORD)).andExpect(status().isUnauthorized());
        mvc.perform(changePassword(token, PASSWORD, "short")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
        mvc.perform(changePassword(token, PASSWORD, "я".repeat(37))).andExpect(status().isBadRequest());
        mvc.perform(changePassword(token, PASSWORD, PASSWORD)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_UNCHANGED"));
        mvc.perform(changePassword(token, PASSWORD, NEW_PASSWORD)).andExpect(status().isNoContent());
        for (MvcResult session : List.of(first, second)) {
            mvc.perform(csr(post("/api/auth/refresh")).cookie(refreshCookie(session)))
                    .andExpect(status().isUnauthorized());
            mvc.perform(bearer(get("/api/auth/me"), body(session).get("accessToken").asText()))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isUnauthorized());
        var next = mvc.perform(loginRequest(user, NEW_PASSWORD)).andExpect(status().isOk()).andReturn();
        String nextToken = body(next).get("accessToken").asText();
        mvc.perform(bearer(get("/api/auth/me"), nextToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        var docsCookie = next.getResponse().getCookie(AuthCookies.SWAGGER);
        assertThat(docsCookie).isNotNull();
        assertThat(docsCookie.isHttpOnly()).isTrue();
        assertThat(docsCookie.getValue()).isNotEqualTo(nextToken);
        mvc.perform(get("/swagger-ui.html").accept(MediaType.TEXT_HTML).cookie(docsCookie))
                .andExpect(status().isFound()).andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/v3/api-docs").cookie(docsCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.bearerFormat").value("JWT"));
        mvc.perform(get("/api/auth/me").cookie(docsCookie)).andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/auth/me"), docsCookie.getValue())).andExpect(status().isUnauthorized());
    }

    @Test
    void rolesAreHierarchicalAndReadAgainOnEachRequest() throws Exception {
        var viewer = createUser(RoleName.VIEWER, false);
        var manager = createUser(RoleName.MANAGER, false);
        var admin = createUser(RoleName.ADMIN, false);
        String viewerToken = login(viewer, PASSWORD).get("accessToken").asText();
        String managerToken = login(manager, PASSWORD).get("accessToken").asText();
        String adminToken = login(admin, PASSWORD).get("accessToken").asText();
        for (String token : List.of(viewerToken, managerToken, adminToken)) {
            mvc.perform(bearer(get("/api/test-roles/viewer"), token)).andExpect(status().isOk());
        }
        mvc.perform(bearer(get("/api/test-roles/manager"), viewerToken)).andExpect(status().isForbidden());
        mvc.perform(bearer(get("/api/test-roles/manager"), managerToken)).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/test-roles/manager"), adminToken)).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/test-roles/admin"), managerToken)).andExpect(status().isForbidden());
        mvc.perform(bearer(get("/api/test-roles/admin"), adminToken)).andExpect(status().isOk());
        mvc.perform(bearer(get("/v3/api-docs"), managerToken)).andExpect(status().isForbidden());
        mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
        jdbc.update("update user_roles set role_id=(select id from roles where name='VIEWER') where user_id=?", admin.getId());
        mvc.perform(bearer(get("/v3/api-docs"), adminToken)).andExpect(status().isForbidden());
        mvc.perform(bearer(get("/api/auth/me"), adminToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("VIEWER"));
    }

    @Test
    void disablingAccountRevokesAllSessionsAndRejectsFutureLogins() throws Exception {
        var user = createUser(RoleName.MANAGER, false);
        var first = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        var second = mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isOk()).andReturn();
        auth.disableAccount(user.getId());
        assertThat(jdbc.queryForObject("select count(*) from refresh_sessions where user_id=? and revoked_at is not null",
                Integer.class, user.getId())).isEqualTo(2);
        for (MvcResult session : List.of(first, second)) {
            mvc.perform(bearer(get("/api/auth/me"), body(session).get("accessToken").asText()))
                    .andExpect(status().isUnauthorized());
            mvc.perform(csr(post("/api/auth/refresh")).cookie(refreshCookie(session)))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(loginRequest(user, PASSWORD)).andExpect(status().isUnauthorized());
    }

    @Test
    void bootstrapAdministratorIsHashedAndIdempotent() throws Exception {
        var admin = users.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow();
        assertThat(admin.getPasswordHash()).startsWith("$2").isNotEqualTo(ADMIN_TEMP_PASSWORD);
        assertThat(passwords.matches(ADMIN_TEMP_PASSWORD, admin.getPasswordHash())).isTrue();
        bootstrap.run(applicationArguments);
        var same = users.findByEmailIgnoreCase(ADMIN_EMAIL).orElseThrow();
        assertThat(same.getId()).isEqualTo(admin.getId());
        assertThat(same.getPasswordHash()).isEqualTo(admin.getPasswordHash());
        assertThat(login(same, ADMIN_TEMP_PASSWORD).get("user").get("roles").get(0).asText()).isEqualTo("ADMIN");
    }

    private UserAccount createUser(RoleName role, boolean mustChange) {
        var user = new UserAccount();
        user.setEmail(UUID.randomUUID() + "@example.test");
        user.setFullName("Test user");
        user.setActive(true);
        user.setPasswordHash(passwords.encode(PASSWORD));
        user.setMustChangePassword(mustChange);
        users.save(user);
        jdbc.update("insert into user_roles(user_id,role_id) select ?,id from roles where name=?",
                user.getId(), role.name());
        return user;
    }

    private JsonNode login(UserAccount user, String password) throws Exception {
        return body(mvc.perform(loginRequest(user, password)).andExpect(status().isOk()).andReturn());
    }

    private MockHttpServletRequestBuilder loginRequest(UserAccount user, String password) throws Exception {
        return loginRequest(user.getEmail(), password);
    }

    private MockHttpServletRequestBuilder loginRequest(String email, String password) throws Exception {
        return csr(post("/api/auth/login")).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password)));
    }

    private MockHttpServletRequestBuilder changePassword(String token, String old, String next) throws Exception {
        return bearer(post("/api/auth/change-password"), token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("currentPassword", old, "newPassword", next)));
    }

    private MockHttpServletRequestBuilder csr(MockHttpServletRequestBuilder request) {
        return request.cookie(csrf.cookie()).header(csrf.headerName(), csrf.token());
    }

    private MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static Cookie refreshCookie(MvcResult result) {
        return result.getResponse().getCookie(AuthCookies.REFRESH);
    }

    private record Csrf(Cookie cookie, String headerName, String token) {}

    @RestController
    static class RoleEndpoints {
        @GetMapping("/api/test-roles/viewer")
        @PreAuthorize("hasRole('VIEWER')")
        String viewer() { return "viewer"; }

        @GetMapping("/api/test-roles/manager")
        @PreAuthorize("hasRole('MANAGER')")
        String manager() { return "manager"; }

        @GetMapping("/api/test-roles/admin")
        @PreAuthorize("hasRole('ADMIN')")
        String admin() { return "admin"; }

        @GetMapping("/api/test-roles/conflict")
        String conflict() { throw new OptimisticLockingFailureException("test"); }
    }
}
