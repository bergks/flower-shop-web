package ru.mirea.flowershop;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.security.AccessTokens.Identity;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_order_list",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=false"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
@Transactional
class OrderListTest {
    private static final UUID ANNA = id(101);
    private static final UUID BORIS = id(102);
    private static final UUID ROSES = id(201);
    private static final UUID TULIPS = id(202);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
    }

    @BeforeEach
    void insertOrders() {
        insertCustomer(ANNA, "Анна Петрова", "anna@example.test");
        insertCustomer(BORIS, "Борис", "boris@example.test");
        insertBouquet(ROSES, "Белые розы");
        insertBouquet(TULIPS, "Тюльпаны");

        insertOrder(1, ANNA, ROSES, 2999.99, "NEW", 1, "Открытка 100%_!", false, false);
        insertOrder(2, BORIS, TULIPS, 3000.00, "CONFIRMED", 2, null, true, false);
        insertOrder(3, ANNA, TULIPS, 4999.99, "CONFIRMED", 3, "Без ленты", true, false);
        insertOrder(4, BORIS, ROSES, 5000.00, "DELIVERED", 3, "Открытка 100abcx", false, false);
        insertOrder(5, ANNA, ROSES, 5000.00, "DELIVERED", 3, null, true, true);
        insertOrder(6, BORIS, TULIPS, 5000.00, "NEW", 4, null, false, false);

        jdbc.update("insert into order_tags (order_id, tag) values (?, ?)", id(2), "подарок");
        jdbc.update("insert into order_tags (order_id, tag) values (?, ?)", id(3), "подарок");
        jdbc.update("insert into order_tags (order_id, tag) values (?, ?)", id(3), "срочно");
        jdbc.update("insert into order_tags (order_id, tag) values (?, ?)", id(5), "подарок");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            '  ПЕТРО  ' | ORD-001,ORD-003
            РОЗ | ORD-001,ORD-004
            ord-002 | ORD-002
            БЕЗ ЛЕН | ORD-003
            999.9 | ORD-001,ORD-003
            % | ORD-001
            _ | ORD-001
            ! | ORD-001
            '  ' | ORD-001,ORD-002,ORD-003,ORD-004,ORD-006
            '' | ORD-001,ORD-002,ORD-003,ORD-004,ORD-006
            """)
    void searchesLiteralSubstrings(String term, String numbers) throws Exception {
        expectOrders(orders().param("search", term), numbers);
    }

    @Test
    void filtersByCustomerAndBouquetIndependently() throws Exception {
        expectOrders(orders().param("customerId", ANNA.toString()), "ORD-001,ORD-003");
        expectOrders(orders().param("bouquetId", TULIPS.toString()), "ORD-002,ORD-003,ORD-006");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            status | CONFIRMED | ORD-002,ORD-003
            paid | false | ORD-001,ORD-004,ORD-006
            paid | true | ORD-002,ORD-003
            archived | false | ORD-001,ORD-002,ORD-003,ORD-004,ORD-006
            archived | true | ORD-005
            tag | подарок | ORD-002,ORD-003
            dateFrom | 2024-01-03 | ORD-003,ORD-004,ORD-006
            dateTo | 2024-01-02 | ORD-001,ORD-002
            amountCategory | LOW | ORD-001
            amountCategory | MEDIUM | ORD-002,ORD-003
            amountCategory | HIGH | ORD-004,ORD-006
            """)
    void appliesEachFilter(String parameter, String value, String numbers) throws Exception {
        expectOrders(orders().param(parameter, value), numbers);
    }

    @Test
    void combinesAllFiltersWithInclusiveDateBounds() throws Exception {
        expectOrders(orders().param("search", "ЛЕНТЫ").param("customerId", ANNA.toString())
                .param("bouquetId", TULIPS.toString()).param("status", "CONFIRMED").param("paid", "true")
                .param("archived", "false").param("tag", "подарок").param("amountCategory", "MEDIUM")
                .param("dateFrom", "2024-01-03").param("dateTo", "2024-01-03")
                .param("priceOperator", "LTE").param("priceValue", "4999.99"), "ORD-003");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            EQ | ORD-002
            GT | ORD-003,ORD-004,ORD-006
            GTE | ORD-002,ORD-003,ORD-004,ORD-006
            LT | ORD-001
            LTE | ORD-001,ORD-002
            """)
    void comparesPrices(String operator, String numbers) throws Exception {
        expectOrders(orders().param("priceOperator", operator).param("priceValue", "3000.00"), numbers);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            orderDate,desc | ORD-006,ORD-003,ORD-004,ORD-002,ORD-001
            orderDate,asc | ORD-001,ORD-002,ORD-003,ORD-004,ORD-006
            totalPrice,ASC | ORD-001,ORD-002,ORD-003,ORD-004,ORD-006
            totalPrice,desc | ORD-004,ORD-006,ORD-003,ORD-002,ORD-001
            customerName,asc | ORD-001,ORD-003,ORD-002,ORD-004,ORD-006
            customerName,DESC | ORD-002,ORD-004,ORD-006,ORD-001,ORD-003
            """)
    void sortsWithStableTieBreak(String sort, String numbers) throws Exception {
        mvc.perform(orders().param("sort", sort)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].orderNumber", contains(numbers.split(","))));
    }

    @Test
    void paginatesFilteredResultsAndReturnsStableMetadata() throws Exception {
        mvc.perform(orders()).andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(5)).andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].orderNumber").value("ORD-006"))
                .andExpect(jsonPath("$.content[0].amountCategory").value("HIGH"));

        mvc.perform(orders().param("tag", "подарок").param("size", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].orderNumber").value("ORD-003"))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(orders().param("tag", "подарок").param("page", "1").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].orderNumber").value("ORD-002"))
                .andExpect(jsonPath("$.content[0].amountCategory").value("MEDIUM"))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(orders().param("page", "2147483647").param("size", "100")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(5));
    }

    @Test
    void returnsAnEmptyPageWhenNothingMatches() throws Exception {
        mvc.perform(orders().param("search", "Несуществующий заказ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.totalPages").value(0));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            customerId | bad
            bouquetId | bad
            status | UNKNOWN
            paid | unknown
            archived | unknown
            amountCategory | UNKNOWN
            priceOperator | NE
            priceOperator | EQ
            priceValue | 3000.00
            dateFrom | 03.01.2024
            dateTo | 2024-02-30
            sort | ''
            sort | version,asc
            sort | orderDate
            sort | totalPrice,sideways
            sort | orderDate,asc,id,asc
            page | -1
            page | abc
            size | 0
            size | 101
            """)
    void rejectsInvalidParameters(String parameter, String value) throws Exception {
        expectBadRequest(orders().param(parameter, value));
    }

    @Test
    void rejectsReversedDatesAndInvalidPrices() throws Exception {
        expectBadRequest(orders().param("dateFrom", "2024-01-04").param("dateTo", "2024-01-01"));
        expectBadRequest(orders().param("priceOperator", "EQ").param("priceValue", "-0.01"));
        expectBadRequest(orders().param("priceOperator", "GTE").param("priceValue", "100000000"));
        expectBadRequest(orders().param("priceOperator", "LTE").param("priceValue", "1.001"));
        expectBadRequest(orders().param("tag", "a".repeat(51)));
    }

    @Test
    void documentsTheQueryParametersInOpenApi() throws Exception {
        var response = mvc.perform(get("/v3/api-docs").with(authentication(signedIn(RoleName.ADMIN))))
                .andExpect(status().isOk()).andReturn().getResponse();
        var parameters = json.readTree(response.getContentAsByteArray())
                .at("/paths/~1api~1orders/get/parameters");
        assertThat(parameters).extracting(p -> p.path("name").asText())
                .containsExactlyInAnyOrder("search", "customerId", "bouquetId", "status", "paid", "archived",
                        "amountCategory", "tag", "priceOperator", "priceValue", "dateFrom", "dateTo", "sort", "page", "size");
        assertThat(parameters).allSatisfy(p -> {
            assertThat(p.path("in").asText()).isEqualTo("query");
            assertThat(p.path("required").asBoolean()).isFalse();
        });
    }

    private void expectOrders(MockHttpServletRequestBuilder request, String numbers) throws Exception {
        mvc.perform(request.param("sort", "totalPrice,asc")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].orderNumber", contains(numbers.split(","))));
    }

    private void expectBadRequest(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request.header("X-Correlation-ID", "order-list-test"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").isString())
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.fieldErrors").isMap())
                .andExpect(jsonPath("$.correlationId").value("order-list-test"));
    }

    private static MockHttpServletRequestBuilder orders() {
        return get("/api/orders").with(authentication(signedIn(RoleName.VIEWER)));
    }

    private static UsernamePasswordAuthenticationToken signedIn(RoleName role) {
        var identity = new Identity(id(301), id(302));
        var user = new CurrentUser(identity.userId(), "staff@example.test", "Test staff", List.of(role), false);
        return UsernamePasswordAuthenticationToken.authenticated(new AuthPrincipal(identity, user), null,
                AuthorityUtils.createAuthorityList("ROLE_" + role.name()));
    }

    private void insertCustomer(UUID id, String name, String email) {
        jdbc.update("insert into customers (id, full_name, phone, email, active) values (?, ?, ?, ?, true)",
                id, name, "+79991234567", email);
    }

    private void insertBouquet(UUID id, String name) {
        jdbc.update("insert into bouquets (id, name, price, active) values (?, ?, 3000, true)", id, name);
    }

    private void insertOrder(int number, UUID customer, UUID bouquet, double price, String status, int day,
                             String description, boolean paid, boolean archived) {
        jdbc.update("""
                insert into orders (id, order_number, customer_id, bouquet_id, quantity, total_price,
                                    status, order_date, description, paid, archived, version, created_at, updated_at)
                values (?, ?, ?, ?, 1, ?, ?, ?, ?, ?, ?, 0, current_timestamp, current_timestamp)
                """, id(number), "ORD-%03d".formatted(number), customer, bouquet, BigDecimal.valueOf(price),
                status, LocalDate.of(2024, 1, day), description, paid, archived);
    }

    private static UUID id(int value) {
        return new UUID(0, value);
    }
}
