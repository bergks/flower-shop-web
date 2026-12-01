package ru.mirea.flowershop;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ru.mirea.flowershop.domain.*;
import ru.mirea.flowershop.dto.AuthDtos.CurrentUser;
import ru.mirea.flowershop.dto.OrderDtos.Create;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.*;
import ru.mirea.flowershop.security.*;
import ru.mirea.flowershop.service.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrderServiceTest {
    private OrderRepository orders; private CustomerRepository customers; private BouquetRepository bouquets;
    private UserAccountRepository users; private AuditService audit; private OrderService service;
    private UUID customerId, bouquetId; private Customer customer; private Bouquet bouquet; private AuthPrincipal principal;

    @BeforeEach void setUp() {
        orders=mock(OrderRepository.class); customers=mock(CustomerRepository.class); bouquets=mock(BouquetRepository.class);
        users=mock(UserAccountRepository.class); audit=mock(AuditService.class);
        service=new OrderService(orders,customers,bouquets,users,audit,Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"),ZoneOffset.UTC));
        EntityManager em=mock(EntityManager.class); Query q=mock(Query.class); when(em.createNativeQuery(anyString())).thenReturn(q); when(q.getSingleResult()).thenReturn(41L); ReflectionTestUtils.setField(service,"entityManager",em);
        customerId=UUID.randomUUID(); bouquetId=UUID.randomUUID(); customer=new Customer();customer.setId(customerId);customer.setActive(true);customer.setFullName("Иван");
        bouquet=new Bouquet();bouquet.setId(bouquetId);bouquet.setActive(true);bouquet.setName("Розы");bouquet.setPrice(new BigDecimal("1500.00"));
        when(customers.findById(customerId)).thenReturn(Optional.of(customer)); when(bouquets.findById(bouquetId)).thenReturn(Optional.of(bouquet));
        principal=new AuthPrincipal(new AccessTokens.Identity(UUID.randomUUID(),UUID.randomUUID()),new CurrentUser(UUID.randomUUID(),"a@b.test","Admin",List.of(),false));
    }

    @Test void createsOrderWithServerNumberAndCalculatedPriceCategory() {
        when(orders.saveAndFlush(any())).thenAnswer(invocation->{Order o=invocation.getArgument(0);o.setId(UUID.randomUUID());return o;});
        var result=service.create(new Create(customerId,bouquetId,2,LocalDate.of(2026,5,20),null,null,false),principal);
        assertThat(result.orderNumber()).isEqualTo("ORD-000041");
        assertThat(result.totalPrice()).isEqualByComparingTo("3000.00");
        assertThat(result.amountCategory()).isEqualTo("MEDIUM");
        assertThat(result.status()).isEqualTo(OrderStatus.NEW);
        verify(audit).record(isNull(),eq("CREATE"),eq("ORDER"),any(),anyString());
    }

    @Test void rejectsInactiveCustomerAndFutureOrderDate() {
        customer.setActive(false);
        assertThatThrownBy(()->service.create(new Create(customerId,bouquetId,1,LocalDate.of(2026,5,20),null,null,false),principal))
                .isInstanceOf(ApiException.class).hasMessageContaining("Inactive customer");
        customer.setActive(true);
        assertThatThrownBy(()->service.create(new Create(customerId,bouquetId,1,LocalDate.of(2026,6,2),null,null,false),principal))
                .isInstanceOf(ApiException.class).hasMessageContaining("future");
        verify(orders,never()).saveAndFlush(any());
    }

    @Test void calculatesLowAndHighCategoriesAtTheAgreedBoundaries() {
        when(orders.saveAndFlush(any())).thenAnswer(invocation->{Order o=invocation.getArgument(0);o.setId(UUID.randomUUID());return o;});
        bouquet.setPrice(new BigDecimal("2999.99"));
        var low=service.create(new Create(customerId,bouquetId,1,LocalDate.of(2026,5,20),null,null,false),principal);
        assertThat(low.amountCategory()).isEqualTo("LOW");
        bouquet.setPrice(new BigDecimal("5000.00"));
        var high=service.create(new Create(customerId,bouquetId,1,LocalDate.of(2026,5,20),null,null,false),principal);
        assertThat(high.amountCategory()).isEqualTo("HIGH");
    }

    @Test void rejectsSkippedStatusAndStaleVersion() {
        var order=new Order();order.setId(UUID.randomUUID());order.setCustomer(customer);order.setBouquet(bouquet);
        order.setQuantity(1);order.setTotalPrice(new BigDecimal("1500.00"));order.setStatus(OrderStatus.NEW);
        order.setOrderDate(LocalDate.of(2026,5,20));ReflectionTestUtils.setField(order,"version",2L);
        when(orders.findById(order.getId())).thenReturn(Optional.of(order));
        var update=new ru.mirea.flowershop.dto.OrderDtos.Update(customerId,bouquetId,1,order.getOrderDate(),null,null,OrderStatus.DELIVERED,false,2L);
        assertThatThrownBy(()->service.update(order.getId(),update,principal)).isInstanceOf(ApiException.class).hasMessageContaining("transition");
        var stale=new ru.mirea.flowershop.dto.OrderDtos.Update(customerId,bouquetId,1,order.getOrderDate(),null,null,OrderStatus.CONFIRMED,false,1L);
        assertThatThrownBy(()->service.update(order.getId(),stale,principal)).isInstanceOf(ApiException.class).hasMessageContaining("stale");
        verify(orders,never()).flush();
    }
}
