package ru.mirea.flowershop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.dto.OrderDtos.TagChange;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.OrderRepository;
import ru.mirea.flowershop.security.AccessTokens.Identity;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.OrderService;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_order_operations",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=false",
        "logging.level.org.springframework=INFO",
        "logging.level.org.hibernate.SQL=INFO"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
class OrderOperationsTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired OrderRepository orders;
    @Autowired OrderService service;
    @Autowired PlatformTransactionManager transactions;

    private final UUID manager = UUID.randomUUID();
    private final UUID otherManager = UUID.randomUUID();
    private final UUID administrator = UUID.randomUUID();
    private final UUID viewer = UUID.randomUUID();
    private final UUID active = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final UUID delivered = UUID.randomUUID();
    private final UUID archived = UUID.randomUUID();
    private final String correlation = "stage6-" + UUID.randomUUID();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void insertFixtures() {
        for (var user : List.of(manager, otherManager, administrator, viewer)) {
            jdbc.update("""
                    insert into user_accounts (id, email, full_name, password_hash, active, must_change_password,
                                               failed_login_attempts, created_at, updated_at)
                    values (?, ?, 'Test staff', 'unused', true, false, 0, current_timestamp, current_timestamp)
                    """, user, user + "@example.test");
        }
        var customer = UUID.randomUUID();
        var bouquet = UUID.randomUUID();
        jdbc.update("""
                insert into customers (id, full_name, phone, email, active)
                values (?, 'Customer', '+79991234567', ?, true)
                """, customer, customer + "@example.test");
        jdbc.update("insert into bouquets (id, name, price, active) values (?, 'Roses', 3000, true)", bouquet);
        insertOrder(active, customer, bouquet, "NEW", false);
        insertOrder(other, customer, bouquet, "NEW", false);
        insertOrder(delivered, customer, bouquet, "DELIVERED", false);
        insertOrder(archived, customer, bouquet, "CANCELLED", true);
    }

    @Test
    void notesUseServerAuthorAndRespectOwnershipAndOrderScope() throws Exception {
        jdbc.update("update user_accounts set full_name = ? where id = ?", "Имя автора из БД", manager);
        var created = body(write(post(notes(active)), manager, RoleName.MANAGER,
                Map.of("content", "Original", "pinned", false, "authorId", administrator, "authorName", "Client name"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.authorId").value(manager.toString()))
                .andExpect(jsonPath("$.authorName").value("Имя автора из БД")));
        String noteId = created.path("id").asText();
        String url = notes(active) + "/" + noteId;
        var edit = Map.of("content", "Updated", "pinned", true, "authorId", otherManager);
        write(put(url), otherManager, RoleName.MANAGER, edit).andExpect(status().isForbidden());
        send(delete(url), otherManager, RoleName.MANAGER).andExpect(status().isForbidden());
        write(put(notes(other) + "/" + noteId), administrator, RoleName.ADMIN, edit)
                .andExpect(status().isNotFound());
        send(delete(notes(other) + "/" + noteId), administrator, RoleName.ADMIN)
                .andExpect(status().isNotFound());
        write(put(url), manager, RoleName.MANAGER, edit).andExpect(status().isOk())
                .andExpect(jsonPath("$.authorId").value(manager.toString()))
                .andExpect(jsonPath("$.createdAt").value(created.path("createdAt").asText()));
        write(put(url), administrator, RoleName.ADMIN, Map.of("content", "Admin edit", "pinned", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.authorId").value(manager.toString()))
                .andExpect(jsonPath("$.authorName").value("Имя автора из БД"));
        send(get(notes(active)), viewer, RoleName.VIEWER).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("Admin edit"))
                .andExpect(jsonPath("$[0].authorName").value("Имя автора из БД"))
                .andExpect(jsonPath("$[0].pinned").value(true)).andExpect(jsonPath("$[0].updatedAt").isString());
        send(delete(url), administrator, RoleName.ADMIN).andExpect(status().isNoContent());
        send(get(notes(active)), viewer, RoleName.VIEWER).andExpect(jsonPath("$").isEmpty());
        assertAudit(UUID.fromString(noteId), manager, "ORDER_NOTE", "CREATE", 1);
        assertAudit(UUID.fromString(noteId), manager, "ORDER_NOTE", "UPDATE", 1);
        assertAudit(UUID.fromString(noteId), administrator, "ORDER_NOTE", "UPDATE", 1);
        assertAudit(UUID.fromString(noteId), administrator, "ORDER_NOTE", "DELETE", 1);
    }

    @Test
    void catalogHttpCrudRequiresAdminForWritesAndValidatesInput() throws Exception {
        String customerUrl = "/api/customers";
        var customer = new HashMap<>(Map.of("fullName", "Клиент проверки", "phone", "+79991234567",
                "email", UUID.randomUUID() + "@example.test"));
        write(post(customerUrl), manager, RoleName.MANAGER, customer).andExpect(status().isForbidden());
        write(post(customerUrl), administrator, RoleName.ADMIN, Map.of("email", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.email").exists());
        var createdCustomer = body(write(post(customerUrl), administrator, RoleName.ADMIN, customer)
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true)));
        String customerPath = customerUrl + "/" + createdCustomer.path("id").asText();
        customer.put("email", customer.get("email").toUpperCase(java.util.Locale.ROOT));
        write(post(customerUrl), administrator, RoleName.ADMIN, customer).andExpect(status().isConflict());
        customer.put("fullName", "Новое имя клиента");
        write(put(customerPath), administrator, RoleName.ADMIN, customer).andExpect(status().isOk());
        send(post(customerPath + "/deactivate"), administrator, RoleName.ADMIN).andExpect(status().isOk());
        send(get(customerPath), viewer, RoleName.VIEWER).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.fullName").value("Новое имя клиента"));
        send(post(customerPath + "/activate"), administrator, RoleName.ADMIN).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        String bouquetUrl = "/api/bouquets";
        var bouquet = Map.of("name", "Букет проверки", "price", 1500);
        write(post(bouquetUrl), viewer, RoleName.VIEWER, bouquet).andExpect(status().isForbidden());
        write(post(bouquetUrl), administrator, RoleName.ADMIN, Map.of("name", "Букет проверки", "price", 0))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.price").exists());
        var createdBouquet = body(write(post(bouquetUrl), administrator, RoleName.ADMIN, bouquet)
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true)));
        String bouquetPath = bouquetUrl + "/" + createdBouquet.path("id").asText();
        write(put(bouquetPath), administrator, RoleName.ADMIN, Map.of("name", "Новое название", "price", 2100))
                .andExpect(status().isOk());
        send(post(bouquetPath + "/deactivate"), manager, RoleName.MANAGER).andExpect(status().isForbidden());
        send(post(bouquetPath + "/deactivate"), administrator, RoleName.ADMIN).andExpect(status().isOk());
        send(get(bouquetPath), viewer, RoleName.VIEWER).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.name").value("Новое название"));
        send(post(bouquetPath + "/activate"), administrator, RoleName.ADMIN).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void orderHttpLifecycleReturnsTimestampsAndProtectsChanges() throws Exception {
        jdbc.execute("create sequence if not exists order_number_seq start with 1000");
        var catalog = service.get(active);
        var payload = new HashMap<String, Object>(Map.of("customerId", catalog.customerId(),
                "bouquetId", catalog.bouquetId(), "quantity", 2, "orderDate", "2024-01-02"));
        write(post("/api/orders"), viewer, RoleName.VIEWER, payload).andExpect(status().isForbidden());
        payload.put("quantity", 1000);
        write(post("/api/orders"), manager, RoleName.MANAGER, payload).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.quantity").exists());
        payload.put("quantity", 2.5);
        write(post("/api/orders"), manager, RoleName.MANAGER, payload).andExpect(status().isBadRequest());
        payload.put("quantity", 2);
        var created = body(write(post("/api/orders"), manager, RoleName.MANAGER, payload)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPrice").value(6000))
                .andExpect(jsonPath("$.createdAt").isString()).andExpect(jsonPath("$.updatedAt").isString()));
        assertThat(created.path("updatedAt")).isEqualTo(created.path("createdAt"));
        UUID id = UUID.fromString(created.path("id").asText());
        String url = "/api/orders/" + id;
        var firstRead = body(send(get(url), viewer, RoleName.VIEWER).andExpect(status().isOk()));
        String createdAt = firstRead.path("createdAt").asText();

        payload.put("status", "CANCELLED");
        payload.put("version", 0.5);
        write(put(url), manager, RoleName.MANAGER, payload).andExpect(status().isBadRequest());
        payload.put("version", 0);
        var cancelled = body(write(put(url), manager, RoleName.MANAGER, payload).andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt").value(createdAt)).andExpect(jsonPath("$.version").value(1)));
        assertThat(OffsetDateTime.parse(cancelled.path("updatedAt").asText()))
                .isAfter(OffsetDateTime.parse(createdAt));
        write(put(url), manager, RoleName.MANAGER, payload).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        send(delete(url).param("version", "1"), manager, RoleName.MANAGER).andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true)).andExpect(jsonPath("$.version").value(2));
        send(post(url + "/restore").param("version", "2"), manager, RoleName.MANAGER).andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false)).andExpect(jsonPath("$.version").value(3));
        send(delete(url).param("version", "3"), manager, RoleName.MANAGER).andExpect(status().isOk());
        send(delete(url + "/permanent").param("version", "4"), manager, RoleName.MANAGER).andExpect(status().isForbidden());
        send(delete(url + "/permanent").param("version", "4"), administrator, RoleName.ADMIN).andExpect(status().isOk());
        send(get(url), viewer, RoleName.VIEWER).andExpect(status().isNotFound());
        assertAudit(id, manager, "ORDER", "CREATE", 1);
        assertAudit(id, administrator, "ORDER", "PERMANENT_DELETE", 1);
    }

    @Test
    void notesAreSortedByPinnedThenCreationAndId() throws Exception {
        insertNote(1, active, true, "2024-01-01", "old pinned");
        insertNote(3, active, true, "2024-01-02", "second pinned");
        insertNote(2, active, true, "2024-01-02", "first pinned");
        insertNote(4, active, false, "2024-01-03", "new unpinned");
        insertNote(5, active, false, "2024-01-02", "old unpinned");
        send(get(notes(active)), viewer, RoleName.VIEWER).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].content", contains(
                        "first pinned", "second pinned", "old pinned", "new unpinned", "old unpinned")));
    }

    @Test
    void archivedNotesAreReadOnlyUntilRestored() throws Exception {
        var note = insertNote(6, archived, false, "2024-01-01", "Archived note");
        var edit = Map.of("content", "Edited", "pinned", true);
        send(get(notes(archived)), viewer, RoleName.VIEWER).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(note.toString()));
        write(post(notes(archived)), manager, RoleName.MANAGER, edit).andExpect(status().isBadRequest());
        write(put(notes(archived) + "/" + note), administrator, RoleName.ADMIN, edit)
                .andExpect(status().isBadRequest());
        send(delete(notes(archived) + "/" + note), administrator, RoleName.ADMIN)
                .andExpect(status().isBadRequest());
        bulk("RESTORE", List.of(item(archived, 0)), Map.of()).andExpect(jsonPath("$.succeeded").value(1));
        write(put(notes(archived) + "/" + note), manager, RoleName.MANAGER, edit).andExpect(status().isOk());
    }

    @Test
    void tagsNormalizeFilterAndIncrementVersionOnlyOnChange() throws Exception {
        String tag = "Stage6-" + active + "/букет";
        String url = tags(active);
        write(post(url), manager, RoleName.MANAGER, Map.of("tag", " " + tag + "  ", "version", 0))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tags[0]").value(tag))
                .andExpect(jsonPath("$.version").value(1));
        send(get("/api/orders").param("tag", " " + tag + " "), viewer, RoleName.VIEWER)
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(active.toString()));
        send(get(url), viewer, RoleName.VIEWER).andExpect(jsonPath("$.version").value(1));
        write(post(url), manager, RoleName.MANAGER, Map.of("tag", tag, "version", 0))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        write(post(url), administrator, RoleName.ADMIN, Map.of("tag", tag, "version", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tags.length()").value(1))
                .andExpect(jsonPath("$.version").value(1));
        send(delete(url).param("tag", " " + tag + " ").param("version", "1"), manager, RoleName.MANAGER)
                .andExpect(status().isOk()).andExpect(jsonPath("$.tags").isEmpty()).andExpect(jsonPath("$.version").value(2));
        send(delete(url).param("tag", tag).param("version", "2"), manager, RoleName.MANAGER)
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertAudit(active, manager, "ORDER", "ADD_TAG", 1);
        assertAudit(active, manager, "ORDER", "REMOVE_TAG", 2);
    }

    @Test
    void tagsAreReadOnlyOnArchivedAndFinishedOrders() throws Exception {
        for (var id : List.of(archived, delivered)) {
            jdbc.update("insert into order_tags (order_id, tag) values (?, 'existing')", id);
            send(get(tags(id)), viewer, RoleName.VIEWER).andExpect(status().isOk())
                    .andExpect(jsonPath("$.tags[0]").value("existing"));
            write(post(tags(id)), manager, RoleName.MANAGER, Map.of("tag", "new", "version", 0))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
            send(delete(tags(id)).param("tag", "existing").param("version", "0"), administrator, RoleName.ADMIN)
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void concurrentTagChangesWithTheSameVersionHaveOneWinner() throws Exception {
        var bothRead = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> addConcurrentTag("one", bothRead));
            var second = pool.submit(() -> addConcurrentTag("two", bothRead));
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("SUCCESS", "VERSION_CONFLICT");
        }
        assertThat(service.tags(active).version()).isEqualTo(1);
        assertThat(service.tags(active).tags()).hasSize(1);
    }

    @Test
    void bulkSupportsAllOperationsAndReportsRuleFailuresIndividually() throws Exception {
        bulk("ARCHIVE", List.of(item(delivered, 0), item(active, 0)), Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.results[0].version").value(1))
                .andExpect(jsonPath("$.results[1].code").value("BUSINESS_RULE_VIOLATION"));
        bulk("RESTORE", List.of(item(delivered, 1)), Map.of())
                .andExpect(jsonPath("$.results[0].version").value(2));
        bulk("CHANGE_STATUS", List.of(item(active, 0)), Map.of("status", "DELIVERED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.results[0].code").value("BUSINESS_RULE_VIOLATION"));
        bulk("CHANGE_STATUS", List.of(item(active, 0)), Map.of("status", "CONFIRMED"))
                .andExpect(jsonPath("$.results[0].version").value(1));
        assertThat(service.get(active).status().name()).isEqualTo("CONFIRMED");
        bulk("ADD_TAG", List.of(item(active, 1), item(delivered, 2)), Map.of("tag", " bulk "))
                .andExpect(jsonPath("$.results[0].version").value(2))
                .andExpect(jsonPath("$.results[1].code").value("BUSINESS_RULE_VIOLATION"));
        assertThat(service.tags(active).tags()).containsExactly("bulk");
        bulk("REMOVE_TAG", List.of(item(active, 2)), Map.of("tag", "bulk"))
                .andExpect(jsonPath("$.results[0].version").value(3));
        assertThat(service.tags(active).tags()).isEmpty();
        assertAudit(delivered, manager, "ORDER", "ARCHIVE", 1);
        assertAudit(delivered, manager, "ORDER", "RESTORE", 1);
        assertAudit(active, manager, "ORDER", "CHANGE_STATUS", 1);
    }

    @Test
    void bulkCommitsSuccessfulOrdersAndReportsStaleAndMissingItemsInInputOrder() throws Exception {
        var missing = UUID.randomUUID();
        bulk("ADD_TAG", List.of(item(active, 0), item(other, 99), item(missing, 0)), Map.of("tag", "team"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.succeeded").value(1)).andExpect(jsonPath("$.failed").value(2))
                .andExpect(jsonPath("$.results[0].id").value(active.toString()))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].id").value(other.toString()))
                .andExpect(jsonPath("$.results[1].code").value("VERSION_CONFLICT"))
                .andExpect(jsonPath("$.results[2].id").value(missing.toString()))
                .andExpect(jsonPath("$.results[2].code").value("NOT_FOUND"));
        assertThat(service.tags(active).tags()).containsExactly("team");
        assertThat(service.tags(other).tags()).isEmpty();
        assertAudit(active, manager, "ORDER", "ADD_TAG", 1);
        assertAudit(other, manager, "ORDER", "ADD_TAG", 0);
    }

    @Test
    void auditWriteFailureRollsBackItsOrderAndLaterItemsStillCommit() throws Exception {
        // Force a real DB error during audit flush, after the tag and version have already been flushed.
        jdbc.execute("alter table audit_events add constraint stage6_audit_reject check (entity_id <> '" + active + "')");
        try {
            bulk("ADD_TAG", List.of(item(active, 0), item(other, 0)), Map.of("tag", "team"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.succeeded").value(1))
                    .andExpect(jsonPath("$.results[0].code").value("CONFLICT"))
                    .andExpect(jsonPath("$.results[1].version").value(1));
            assertThat(service.tags(active).tags()).isEmpty();
            assertThat(service.tags(active).version()).isZero();
            assertThat(service.tags(other).tags()).containsExactly("team");
            assertAudit(active, manager, "ORDER", "ADD_TAG", 0);
            assertAudit(other, manager, "ORDER", "ADD_TAG", 1);
        } finally {
            jdbc.execute("alter table audit_events drop constraint stage6_audit_reject");
        }
    }

    @Test
    void validatesAuthorizationAndWholeBatchBeforeAnyChanges() throws Exception {
        var note = insertNote(7, active, false, "2024-01-01", "A note");
        var noteBody = Map.of("content", "Valid");
        var tagBody = Map.of("tag", "valid", "version", 0);
        var batch = Map.of("operation", "ADD_TAG", "items", List.of(item(active, 0)), "tag", "valid");
        mvc.perform(post("/api/orders/bulk").contentType(APPLICATION_JSON).content(json.writeValueAsString(batch)))
                .andExpect(status().isUnauthorized());
        write(post("/api/orders/bulk"), viewer, RoleName.VIEWER, batch).andExpect(status().isForbidden());
        write(post(notes(active)), viewer, RoleName.VIEWER, noteBody).andExpect(status().isForbidden());
        write(put(notes(active) + "/" + note), viewer, RoleName.VIEWER, noteBody).andExpect(status().isForbidden());
        send(delete(notes(active) + "/" + note), viewer, RoleName.VIEWER).andExpect(status().isForbidden());
        write(post(tags(active)), viewer, RoleName.VIEWER, tagBody).andExpect(status().isForbidden());
        send(delete(tags(active)).param("tag", "valid").param("version", "0"), viewer, RoleName.VIEWER)
                .andExpect(status().isForbidden());

        write(post(notes(active)), manager, RoleName.MANAGER, Map.of("content", " \t\n ")).andExpect(status().isBadRequest());
        write(post(tags(active)), manager, RoleName.MANAGER, Map.of("tag", " ")).andExpect(status().isBadRequest());
        write(post(tags(active)), manager, RoleName.MANAGER, Map.of("tag", "a".repeat(51), "version", 0))
                .andExpect(status().isBadRequest());
        write(post(tags(active)), manager, RoleName.MANAGER, Map.of("tag", "valid", "version", 0.5))
                .andExpect(status().isBadRequest());
        send(delete(tags(active)).param("tag", "valid").param("version", "-1"), manager, RoleName.MANAGER)
                .andExpect(status().isBadRequest());

        var validItems = List.of(item(active, 0));
        bulk("ARCHIVE", List.of(), Map.of()).andExpect(status().isBadRequest());
        bulk("ARCHIVE", Collections.nCopies(101, item(active, 0)), Map.of())
                .andExpect(status().isBadRequest());
        bulk("ADD_TAG", List.of(item(active, 0), item(active, 0)), Map.of("tag", "team"))
                .andExpect(status().isBadRequest());
        bulk("ADD_TAG", validItems, Map.of()).andExpect(status().isBadRequest());
        bulk("REMOVE_TAG", validItems, Map.of("tag", "   ")).andExpect(status().isBadRequest());
        bulk("CHANGE_STATUS", validItems, Map.of()).andExpect(status().isBadRequest());
        bulk("CHANGE_STATUS", validItems, Map.of("status", "INVALID")).andExpect(status().isBadRequest());
        bulk("ADD_TAG", List.of(item(active, -1)), Map.of("tag", "test")).andExpect(status().isBadRequest());
        bulk("ADD_TAG", List.of(Map.of("id", active, "version", 0.5)), Map.of("tag", "test"))
                .andExpect(status().isBadRequest());
        bulk("ADD_TAG", List.of(Map.of("id", active)), Map.of("tag", "test")).andExpect(status().isBadRequest());
        bulk("ARCHIVE", List.of(Map.of("id", "invalid", "version", 0)), Map.of()).andExpect(status().isBadRequest());
        assertThat(service.tags(active).version()).isZero();
    }

    private String addConcurrentTag(String tag, CyclicBarrier bothRead) {
        try {
            new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
                assertThat(orders.findById(active).orElseThrow().getVersion()).isZero();
                try {
                    bothRead.await(10, TimeUnit.SECONDS);
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
                service.changeTag(active, new TagChange(tag, 0L), true, principal(manager, RoleName.MANAGER));
            });
            return "SUCCESS";
        } catch (ApiException exception) {
            return exception.code();
        }
    }

    private void insertOrder(UUID id, UUID customer, UUID bouquet, String status, boolean archived) {
        jdbc.update("""
                insert into orders (id, order_number, customer_id, bouquet_id, quantity, total_price,
                                    status, order_date, paid, archived, version, created_at, updated_at)
                values (?, ?, ?, ?, 1, 3000, ?, DATE '2024-01-01', false, ?, 0, current_timestamp, current_timestamp)
                """, id, "ORD-" + id, customer, bouquet, status, archived);
    }

    private UUID insertNote(int number, UUID order, boolean pinned, String date, String content) {
        var id = new UUID(order.getMostSignificantBits(), number);
        var timestamp = OffsetDateTime.parse(date + "T12:00:00Z");
        jdbc.update("""
                insert into order_notes (id, order_id, author_id, content, pinned, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """, id, order, manager, content, pinned, timestamp, timestamp);
        return id;
    }

    private void assertAudit(UUID entity, UUID actor, String type, String event, int count) {
        assertThat(jdbc.queryForObject("""
                select count(*) from audit_events where entity_id = ? and user_id = ? and entity_type = ?
                and event_type = ? and correlation_id = ?
                """, Integer.class, entity, actor, type, event, correlation)).isEqualTo(count);
    }

    private ResultActions bulk(String operation, List<?> items, Map<String, ?> parameters) throws Exception {
        var payload = new HashMap<String, Object>(parameters);
        payload.put("operation", operation);
        payload.put("items", items);
        return write(post("/api/orders/bulk"), manager, RoleName.MANAGER, payload);
    }

    private ResultActions write(MockHttpServletRequestBuilder request, UUID actor, RoleName role, Object value)
            throws Exception {
        return send(request.contentType(APPLICATION_JSON).content(json.writeValueAsBytes(value)), actor, role);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, UUID actor, RoleName role) throws Exception {
        return mvc.perform(request.header("X-Correlation-ID", correlation)
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(principal(actor, role), null,
                        AuthorityUtils.createAuthorityList("ROLE_" + role.name())))));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static AuthPrincipal principal(UUID id, RoleName role) {
        return new AuthPrincipal(new Identity(id, UUID.randomUUID()),
                new CurrentUser(id, id + "@example.test", "Test staff", List.of(role), false));
    }

    private static Map<String, Object> item(UUID id, long version) {
        return Map.of("id", id, "version", version);
    }

    private static String notes(UUID orderId) {
        return "/api/orders/" + orderId + "/notes";
    }

    private static String tags(UUID orderId) {
        return "/api/orders/" + orderId + "/tags";
    }
}
