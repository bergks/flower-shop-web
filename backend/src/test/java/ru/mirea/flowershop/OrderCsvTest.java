package ru.mirea.flowershop;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.security.AccessTokens.Identity;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_order_csv",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=false"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
class OrderCsvTest {
    private static final String HEADER = "orderNumber;customerId;bouquetId;quantity;orderDate;deliveryDate;"
            + "status;paid;description;totalPrice;amountCategory;archived;version\n";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private final UUID manager = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final UUID bouquet = UUID.randomUUID();
    private final String correlation = "csv-" + UUID.randomUUID();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void fixtures() {
        jdbc.execute("create sequence if not exists order_number_seq start with 1000");
        jdbc.update("""
                insert into user_accounts (id, email, full_name, password_hash, active, must_change_password,
                                           failed_login_attempts, created_at, updated_at)
                values (?, ?, 'Test manager', 'unused', true, false, 0, current_timestamp, current_timestamp)
                """, manager, manager + "@example.test");
        jdbc.update("""
                insert into customers (id, full_name, phone, email, active)
                values (?, ' =Иван', '+79991234567', ?, true)
                """, customer, customer + "@example.test");
        jdbc.update("insert into bouquets (id, name, price, active) values (?, '@Розы', 3000, true)", bouquet);
    }

    @Test
    void exportsAllMatchingRowsWithBomEscapingFormulaProtectionAndSorting() throws Exception {
        String text = "=1+2; \"Привет\"\nВторая строка";
        var first = insertOrder("CONFIRMED", false, 3900, text, true);
        var second = insertOrder("CONFIRMED", false, 4500, "'=literal", true);
        var filtered = insertOrder("NEW", false, 4200, "Excluded", true);
        var unpaid = insertOrder("CONFIRMED", false, 4999, "Excluded", false);
        for (var order : List.of(first, second, filtered, unpaid)) {
            jdbc.update("insert into order_tags (order_id, tag) values (?, 'csv')", order);
        }
        var result = mvc.perform(get("/api/orders/export").with(authentication(signedIn(RoleName.VIEWER)))
                        .param("customerId", customer.toString()).param("tag", "csv").param("status", "CONFIRMED")
                        .param("paid", "true").param("amountCategory", "MEDIUM").param("sort", "totalPrice,desc")
                        .param("page", "99").param("size", "1"))
                .andExpect(status().isOk()).andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"orders.csv\""))
                .andReturn();
        var bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        var csv = new String(bytes, StandardCharsets.UTF_8);
        assertThat(csv).contains("\"\"Привет\"\"", "\nВторая строка");
        var format = CSVFormat.DEFAULT.builder().setDelimiter(';').setHeader().setSkipHeaderRecord(true).get();
        try (var parser = CSVParser.builder().setFormat(format).setCharSequence(csv.substring(1)).get()) {
            assertThat(parser.getHeaderNames()).containsExactly("orderNumber", "customerId", "customerName", "bouquetId",
                    "bouquetName", "quantity", "orderDate", "deliveryDate", "status", "paid", "description", "totalPrice",
                    "amountCategory", "archived", "version");
            var records = parser.getRecords();
            assertThat(records).hasSize(2);
            assertThat(records.get(0).get("orderNumber")).isEqualTo(number(second));
            assertThat(records.get(0).get("description")).isEqualTo("''=literal");
            assertThat(records.get(1).get("orderNumber")).isEqualTo(number(first));
            assertThat(records.get(1).get("description")).isEqualTo("'" + text);
            assertThat(records.get(1).get("customerName")).isEqualTo("' =Иван");
            assertThat(records.get(1).get("bouquetName")).isEqualTo("'@Розы");
            assertThat(records.get(1).get("orderDate")).isEqualTo("2024-01-02");
            assertThat(records.get(1).get("totalPrice")).isEqualTo("3900.00");
        }
        upload("apply", "UPSERT", bytes, RoleName.MANAGER).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(2)).andExpect(jsonPath("$.failed").value(0));
        assertThat(description(first)).isEqualTo(text);
        assertThat(description(second)).isEqualTo("'=literal");
    }

    @Test
    void previewDoesNotWriteOrConsumeSequenceAndCreateOnlyGeneratesNumbers() throws Exception {
        var existing = insertOrder("NEW", false, 3500, null, false);
        long sequence = nextSequenceValue();
        String reserved = "ORD-%06d".formatted(sequence);
        String csv = "\uFEFF" + HEADER + row("", 1, "", "", "First", "true", "")
                + row(reserved, 2, "NEW", "true", "Second", "false", "")
                + row(number(existing), 1, "", "", "", "false", "");
        upload("preview", "CREATE_ONLY", csv).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.failed").value(1)).andExpect(jsonPath("$.rows[0].row").value(2))
                .andExpect(jsonPath("$.rows[0].action").value("CREATE"))
                .andExpect(jsonPath("$.rows[0].data.status").value("NEW"))
                .andExpect(jsonPath("$.rows[0].data.paid").value(false))
                .andExpect(jsonPath("$.rows[2].errors[0].code").value("ORDER_ALREADY_EXISTS"));
        assertThat(nextSequenceValue()).isEqualTo(sequence);
        assertThat(orderCount()).isEqualTo(1);
        assertThat(auditCount("CREATE")).isZero();
        upload("apply", "CREATE_ONLY", csv).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2)).andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.rows[0].id").isString())
                .andExpect(jsonPath("$.rows[0].orderNumber").value(reserved))
                .andExpect(jsonPath("$.rows[1].orderNumber").value("ORD-%06d".formatted(sequence + 1)));
        assertThat(orderCount()).isEqualTo(3);
        assertThat(auditCount("CREATE")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select total_price from orders where order_number = ?", Integer.class, reserved))
                .isEqualTo(3000);
        assertThat(jdbc.queryForObject("select archived from orders where order_number = ?", Boolean.class, reserved))
                .isFalse();
    }

    @Test
    void upsertRevalidatesVersionAndKeepsHistoricalPriceUntilQuantityChanges() throws Exception {
        var order = insertOrder("NEW", false, 4200, null, false);
        var csv = HEADER + row(number(order), 1, "CONFIRMED", "", "Updated", "true", "0");
        upload("preview", "UPSERT", csv).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1)).andExpect(jsonPath("$.rows[0].id").value(order.toString()));
        assertThat(version(order)).isZero();
        upload("apply", "UPSERT", csv).andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.rows[0].id").value(order.toString()))
                .andExpect(jsonPath("$.rows[0].orderNumber").value(number(order)))
                .andExpect(jsonPath("$.rows[0].data.version").value(1));
        assertThat(total(order)).isEqualTo(4200);
        assertThat(jdbc.queryForObject("select archived from orders where id = ?", Boolean.class, order)).isFalse();
        upload("apply", "UPSERT", csv).andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.rows[0].errors[0].code").value("VERSION_CONFLICT"));
        upload("apply", "UPSERT", HEADER + row(number(order), 2, "", "", "Updated", "", ""))
                .andExpect(jsonPath("$.rows[0].errors[0].field").value("version"));
        upload("apply", "UPSERT", HEADER + row(number(order), 2, "", "", "Updated", "", "1")
                + row("external-number", 1, "", "", "New", "", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.updated").value(1)).andExpect(jsonPath("$.created").value(1));
        assertThat(total(order)).isEqualTo(6000);
        assertThat(auditCount("UPDATE")).isEqualTo(2);
    }

    @Test
    void reportsDuplicateInvalidUnknownAndInactiveReferencesAsRowErrors() throws Exception {
        jdbc.update("update customers set active=false where id=?", customer);
        jdbc.update("update bouquets set active=false where id=?", bouquet);
        String creatable = row("", 1, "", "", "", "", "");
        String csv = HEADER + row("same", 1, "", "", "", "", "") + row("same", 1, "", "", "", "", "")
                + creatable + creatable.replace(customer.toString(), UUID.randomUUID().toString())
                + creatable.replace(customer.toString(), "bad-uuid").replace("2024-01-02", "2024-02-31")
                + row("", 1, "DELIVERED", "", "", "", "");
        upload("apply", "UPSERT", csv).andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(6))
                .andExpect(jsonPath("$.rows[0].errors[0].code").value("DUPLICATE_ORDER_NUMBER"))
                .andExpect(jsonPath("$.rows[1].errors[0].code").value("DUPLICATE_ORDER_NUMBER"))
                .andExpect(jsonPath("$.rows[2].errors[0].code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.rows[3].errors[0].code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.rows[4].errors.length()").value(2))
                .andExpect(jsonPath("$.rows[5].errors[0].field").value("status"));
        jdbc.update("update customers set active=true where id=?", customer);
        upload("preview", "CREATE_ONLY", HEADER + creatable)
                .andExpect(jsonPath("$.rows[0].errors[0].message").value("Inactive bouquet cannot be used for an order"));
        upload("preview", "CREATE_ONLY", HEADER + creatable.replace(bouquet.toString(), UUID.randomUUID().toString()))
                .andExpect(jsonPath("$.rows[0].errors[0].code").value("NOT_FOUND"));
        assertThat(orderCount()).isZero();
    }

    @Test
    void preservesOrderRulesForDatesTransitionsArchivedAndCompletedOrders() throws Exception {
        var active = insertOrder("NEW", false, 3400, "", false);
        var completed = insertOrder("DELIVERED", false, 4100, "", false);
        var archived = insertOrder("DELIVERED", true, 4100, null, false);
        String badRules = HEADER + row(number(active), 1, "DELIVERED", "", "", "", "0")
                + row(number(completed), 2, "", "", "", "", "0") + row(number(archived), 1, "", "true", "", "false", "0")
                + row("", 0, "", "", "", "", "") + row("", 1, "", "", "", "", "").replace("2024-01-02;;", "2024-01-02;2024-01-01;");
        upload("preview", "UPSERT", badRules).andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(5));
        jdbc.update("update customers set active=false where id=?", customer);
        jdbc.update("update bouquets set active=false where id=?", bouquet);
        upload("apply", "UPSERT", HEADER + row(number(completed), 1, "", "true", "", "", "0"))
                .andExpect(jsonPath("$.updated").value(1));
        assertThat(jdbc.queryForObject("select paid from orders where id = ?", Boolean.class, completed)).isTrue();
        assertThat(total(completed)).isEqualTo(4100);
        assertThat(version(archived)).isZero();
    }

    @Test
    void commitsOtherRowsWhenAnAuditInsertFailsAfterAnOrderUpdate() throws Exception {
        var first = insertOrder("NEW", false, 4000, "Before", false);
        var rejected = insertOrder("NEW", false, 4100, "Before", false);
        var last = insertOrder("NEW", false, 4200, "Before", false);
        String csv = HEADER + row(number(first), 1, "", "", "After", "", "0")
                + row(number(rejected), 1, "", "", "After", "", "0")
                + row(number(last), 1, "", "", "After", "", "0");
        jdbc.execute("alter table audit_events add constraint csv_reject_audit check (entity_id <> '" + rejected + "')");
        try {
            upload("apply", "UPSERT", csv).andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(2))
                    .andExpect(jsonPath("$.failed").value(1))
                    .andExpect(jsonPath("$.rows[1].errors[0].code").value("CONFLICT"));
            assertThat(description(first)).isEqualTo("After");
            assertThat(description(rejected)).isEqualTo("Before");
            assertThat(version(rejected)).isZero();
            assertThat(description(last)).isEqualTo("After");
            assertThat(auditCount("UPDATE")).isEqualTo(2);
        } finally {
            jdbc.execute("alter table audit_events drop constraint csv_reject_audit");
        }
    }

    @Test
    void rejectsMalformedWholeFilesAndLimitsBeforeApplyingAnyRows() throws Exception {
        String row = row("", 1, "", "", "", "", "");
        for (String invalid : List.of("", HEADER, "customerId;quantity\n", HEADER.replace("version", "quantity") + row,
                HEADER + row + "\"unfinished", HEADER + row.repeat(1001))) {
            upload("apply", "UPSERT", invalid).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CSV")).andExpect(jsonPath("$.correlationId").value(correlation));
        }
        upload("preview", "UPSERT", new byte[5 * 1024 * 1024 + 1], RoleName.MANAGER)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CSV"));
        upload("preview", "UPSERT", new byte[]{(byte) 0xC3, 0x28}, RoleName.MANAGER)
                .andExpect(status().isBadRequest());
        upload("apply", "UPSERT", HEADER + row + "bad;width\n").andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(1)).andExpect(jsonPath("$.rows[1].action").value("ERROR"));
        assertThat(orderCount()).isEqualTo(1);
    }

    @Test
    void checksRoleAccessAndUsesListingValidationOnExport() throws Exception {
        String csv = HEADER + row("", 1, "", "", "", "", "");
        for (String endpoint : List.of("preview", "apply")) {
            upload(endpoint, "CREATE_ONLY", csv.getBytes(StandardCharsets.UTF_8), RoleName.VIEWER)
                    .andExpect(status().isForbidden());
            mvc.perform(multipart("/api/orders/import/" + endpoint).file(file(csv.getBytes(StandardCharsets.UTF_8)))
                            .param("mode", "CREATE_ONLY")).andExpect(status().isUnauthorized());
        }
        upload("preview", "INVALID", csv).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/export").with(authentication(signedIn(RoleName.VIEWER))).param("sort", "invalid,asc"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/api/orders/export").with(authentication(signedIn(RoleName.VIEWER))).param("priceOperator", "EQ"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/export")).andExpect(status().isUnauthorized());
    }

    private ResultActions upload(String endpoint, String mode, String csv) throws Exception {
        return upload(endpoint, mode, csv.getBytes(StandardCharsets.UTF_8), RoleName.MANAGER);
    }

    private ResultActions upload(String endpoint, String mode, byte[] csv, RoleName role) throws Exception {
        return mvc.perform(multipart("/api/orders/import/" + endpoint).file(file(csv)).param("mode", mode)
                .header("X-Correlation-ID", correlation).with(authentication(signedIn(role))));
    }

    private static MockMultipartFile file(byte[] csv) {
        return new MockMultipartFile("file", "orders.csv", "text/csv", csv);
    }

    private UsernamePasswordAuthenticationToken signedIn(RoleName role) {
        var user = new CurrentUser(manager, manager + "@example.test", "Test user", List.of(role), false);
        return UsernamePasswordAuthenticationToken.authenticated(new AuthPrincipal(new Identity(manager, UUID.randomUUID()), user),
                null, AuthorityUtils.createAuthorityList("ROLE_" + role.name()));
    }

    private String row(String number, int quantity, String status, String paid, String description, String archived, String version) {
        return "%s;%s;%s;%d;2024-01-02;;%s;%s;%s;1.25;LOW;%s;%s\n"
                .formatted(number, customer, bouquet, quantity, status, paid, description, archived, version);
    }

    private UUID insertOrder(String status, boolean archived, int price, String description, boolean paid) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into orders(id, order_number, customer_id, bouquet_id, quantity, total_price, status,
                    order_date, description, paid, archived, version, created_at, updated_at)
                values (?, ?, ?, ?, 1, ?, ?, DATE '2024-01-02', ?, ?, ?, 0, current_timestamp, current_timestamp)
                """, id, number(id), customer, bouquet, price, status, description, paid, archived);
        return id;
    }

    private static String number(UUID id) {
        return "ORD-" + id;
    }

    private int orderCount() {
        return jdbc.queryForObject("select count(*) from orders where customer_id = ?", Integer.class, customer);
    }

    private long nextSequenceValue() {
        return jdbc.queryForObject("select base_value from information_schema.sequences where sequence_name='ORDER_NUMBER_SEQ'", Long.class);
    }

    private long version(UUID order) {
        return jdbc.queryForObject("select version from orders where id = ?", Long.class, order);
    }

    private int total(UUID order) {
        return jdbc.queryForObject("select total_price from orders where id = ?", Integer.class, order);
    }

    private String description(UUID order) {
        return jdbc.queryForObject("select description from orders where id = ?", String.class, order);
    }

    private int auditCount(String event) {
        return jdbc.queryForObject("select count(*) from audit_events where correlation_id = ? and user_id = ? and event_type = ?",
                Integer.class, correlation, manager, event);
    }
}
