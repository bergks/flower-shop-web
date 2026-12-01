package ru.mirea.flowershop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.security.AccessTokens.Identity;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flower_shop_analytics",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.defer-datasource-initialization=true",
        "app.bootstrap-admin.enabled=false"
})
@ActiveProfiles({"test", "local"})
@AutoConfigureMockMvc
@Transactional
class AnalyticsTest {
    private static final String PATH = "/api/analytics/summary";
    private static final UUID FIRST_CUSTOMER = id(101);
    private static final UUID SECOND_CUSTOMER = id(102);
    private static final UUID FIRST_BOUQUET = id(201);
    private static final UUID SECOND_BOUQUET = id(202);
    private static final UUID THIRD_BOUQUET = id(203);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.jwt.secret-base64", () -> Base64.getEncoder().encodeToString(key));
    }

    @Test
    void aggregatesHistoricalOrdersAndSeparatesEntitiesWithIdenticalNames() throws Exception {
        customer(FIRST_CUSTOMER, "Same customer name", true);
        customer(SECOND_CUSTOMER, "Same customer name", false);
        customer(id(103), "Without orders", false);
        bouquet(FIRST_BOUQUET, "Same bouquet name", false);
        bouquet(SECOND_BOUQUET, "Same bouquet name", true);
        bouquet(THIRD_BOUQUET, "Other bouquet", true);
        bouquet(id(204), "Without orders", false);

        order(FIRST_CUSTOMER, FIRST_BOUQUET, "NEW", "2999.99", 1, true, false);
        order(SECOND_CUSTOMER, FIRST_BOUQUET, "DELIVERED", "3000.00", 1, false, true);
        order(FIRST_CUSTOMER, SECOND_BOUQUET, "DELIVERED", "4999.99", 40, true, false);
        order(SECOND_CUSTOMER, SECOND_BOUQUET, "CANCELLED", "5000.00", 40, true, true);
        order(SECOND_CUSTOMER, SECOND_BOUQUET, "CANCELLED", "8000.00", 90, false, false);
        order(SECOND_CUSTOMER, SECOND_BOUQUET, "CANCELLED", "3000.00", 90, false, false);
        order(FIRST_CUSTOMER, THIRD_BOUQUET, "CONFIRMED", "5000.00", 1, false, false);

        summary(RoleName.VIEWER)
                .andExpect(jsonPath("$.metrics.totalOrders").value(7))
                .andExpect(jsonPath("$.metrics.nonArchivedOrders").value(5))
                .andExpect(jsonPath("$.metrics.archivedOrders").value(2))
                .andExpect(jsonPath("$.metrics.paidOrders").value(3))
                .andExpect(jsonPath("$.metrics.totalCustomers").value(3))
                .andExpect(jsonPath("$.metrics.totalBouquets").value(4))
                .andExpect(jsonPath("$.metrics.averageOrderPrice").value(4571.43))
                .andExpect(jsonPath("$.metrics.minOrderPrice").value(2999.99))
                .andExpect(jsonPath("$.metrics.maxOrderPrice").value(8000.00))
                .andExpect(jsonPath("$.metrics.deliveredRevenue").value(7999.99))
                .andExpect(jsonPath("$.metrics.cancellationRatePercent").value(42.86))
                .andExpect(jsonPath("$.byStatus[*].status", contains("NEW", "CONFIRMED", "IN_DELIVERY", "DELIVERED", "CANCELLED")))
                .andExpect(jsonPath("$.byStatus[*].count", contains(1, 1, 0, 2, 3)))
                .andExpect(jsonPath("$.byAmountCategory[*].category", contains("LOW", "MEDIUM", "HIGH")))
                .andExpect(jsonPath("$.byAmountCategory[*].count", contains(1, 3, 3)))
                .andExpect(jsonPath("$.byCustomer[*].id", contains(SECOND_CUSTOMER.toString(), FIRST_CUSTOMER.toString())))
                .andExpect(jsonPath("$.byCustomer[*].name", contains("Same customer name", "Same customer name")))
                .andExpect(jsonPath("$.byCustomer[*].count", contains(4, 3)))
                .andExpect(jsonPath("$.byBouquet[*].id", contains(SECOND_BOUQUET.toString(), FIRST_BOUQUET.toString(), THIRD_BOUQUET.toString())))
                .andExpect(jsonPath("$.byBouquet[*].name", contains("Same bouquet name", "Same bouquet name", "Other bouquet")))
                .andExpect(jsonPath("$.byBouquet[*].count", contains(4, 2, 1)))
                .andExpect(jsonPath("$.mostPopularBouquet.id").value(FIRST_BOUQUET.toString()))
                .andExpect(jsonPath("$.mostPopularBouquet.name").value("Same bouquet name"))
                .andExpect(jsonPath("$.mostPopularBouquet.count").value(2));
    }

    @Test
    void returnsZerosAndNullMoneyStatisticsWhenDatabaseIsEmpty() throws Exception {
        summary(RoleName.MANAGER)
                .andExpect(jsonPath("$.metrics.totalOrders").value(0))
                .andExpect(jsonPath("$.metrics.nonArchivedOrders").value(0))
                .andExpect(jsonPath("$.metrics.archivedOrders").value(0))
                .andExpect(jsonPath("$.metrics.paidOrders").value(0))
                .andExpect(jsonPath("$.metrics.totalCustomers").value(0))
                .andExpect(jsonPath("$.metrics.totalBouquets").value(0))
                .andExpect(jsonPath("$.metrics.deliveredRevenue").value(0.0))
                .andExpect(jsonPath("$.metrics.cancellationRatePercent").value(0.0))
                .andExpect(jsonPath("$.metrics.averageOrderPrice").value(nullValue()))
                .andExpect(jsonPath("$.metrics.minOrderPrice").value(nullValue()))
                .andExpect(jsonPath("$.metrics.maxOrderPrice").value(nullValue()))
                .andExpect(jsonPath("$.mostPopularBouquet").value(nullValue()))
                .andExpect(jsonPath("$.byCustomer").isEmpty())
                .andExpect(jsonPath("$.byBouquet").isEmpty())
                .andExpect(jsonPath("$.byStatus[*].count", contains(0, 0, 0, 0, 0)))
                .andExpect(jsonPath("$.byAmountCategory[*].count", contains(0, 0, 0)));
    }

    @Test
    void excludesAllCancelledOrdersFromPopularityEvenWhenPaid() throws Exception {
        customer(FIRST_CUSTOMER, "Customer", true);
        bouquet(FIRST_BOUQUET, "Bouquet", true);
        order(FIRST_CUSTOMER, FIRST_BOUQUET, "CANCELLED", "4500.00", 1, true, true);
        summary(RoleName.ADMIN)
                .andExpect(jsonPath("$.metrics.deliveredRevenue").value(0.0))
                .andExpect(jsonPath("$.metrics.cancellationRatePercent").value(100.0))
                .andExpect(jsonPath("$.metrics.paidOrders").value(1))
                .andExpect(jsonPath("$.mostPopularBouquet").value(nullValue()));
    }

    @Test
    void breaksPopularityTiesByUuidAndRoundsHalfUp() throws Exception {
        customer(FIRST_CUSTOMER, "Customer", true);
        bouquet(SECOND_BOUQUET, "Same name", true);
        bouquet(FIRST_BOUQUET, "Same name", true);
        order(FIRST_CUSTOMER, SECOND_BOUQUET, "NEW", "3000.00", 5, false, false);
        order(FIRST_CUSTOMER, FIRST_BOUQUET, "DELIVERED", "3000.01", 1, false, false);
        summary(RoleName.VIEWER)
                .andExpect(jsonPath("$.metrics.averageOrderPrice").value(3000.01))
                .andExpect(jsonPath("$.byBouquet[*].id", contains(FIRST_BOUQUET.toString(), SECOND_BOUQUET.toString())))
                .andExpect(jsonPath("$.mostPopularBouquet.id").value(FIRST_BOUQUET.toString()));
    }

    @ParameterizedTest
    @EnumSource(RoleName.class)
    void permitsAllRoles(RoleName role) throws Exception {
        summary(role).andExpect(jsonPath("$.metrics.totalOrders").value(0));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private ResultActions summary(RoleName role) throws Exception {
        var user = new CurrentUser(id(900), "staff@example.test", "Test staff", List.of(role), false);
        var principal = new AuthPrincipal(new Identity(user.id(), id(901)), user);
        var authenticated = UsernamePasswordAuthenticationToken.authenticated(principal, null,
                AuthorityUtils.createAuthorityList("ROLE_" + role.name()));
        return mvc.perform(get(PATH).with(authentication(authenticated))).andExpect(status().isOk());
    }

    private void customer(UUID id, String name, boolean active) {
        jdbc.update("insert into customers (id, full_name, phone, email, active) values (?, ?, '+79991234567', ?, ?)",
                id, name, id + "@example.test", active);
    }

    private void bouquet(UUID id, String name, boolean active) {
        jdbc.update("insert into bouquets (id, name, price, active) values (?, ?, 12000.00, ?)", id, name, active);
    }

    private void order(UUID customer, UUID bouquet, String status, String price, int quantity, boolean paid, boolean archived) {
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into orders (id, order_number, customer_id, bouquet_id, quantity, total_price,
                                    status, order_date, paid, archived, version, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, DATE '2024-01-02', ?, ?, 0, current_timestamp, current_timestamp)
                """, id, "ORD-" + id, customer, bouquet, quantity, new BigDecimal(price), status, paid, archived);
    }

    private static UUID id(int value) {
        return new UUID(0, value);
    }
}
