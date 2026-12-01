package ru.mirea.flowershop.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ru.mirea.flowershop.domain.*; import ru.mirea.flowershop.dto.OrderDtos.*; import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.*; import ru.mirea.flowershop.security.AuthPrincipal;
import java.math.BigDecimal; import java.time.*; import java.util.*;

@Service @Transactional
public class OrderService {
 private final OrderRepository orders; private final CustomerRepository customers; private final BouquetRepository bouquets; private final UserAccountRepository users; private final AuditService audit; private final Clock clock;
 @PersistenceContext private EntityManager entityManager;
 public OrderService(OrderRepository o,CustomerRepository c,BouquetRepository b,UserAccountRepository u,AuditService a,Clock cl){orders=o;customers=c;bouquets=b;users=u;audit=a;clock=cl;}
 @Transactional(readOnly=true) public List<View> list(){return orders.findByArchivedFalse().stream().map(OrderService::view).toList();}
 @Transactional(readOnly=true) public View get(UUID id){return view(find(id));}
 public View create(Create r,AuthPrincipal p){validateDates(r.orderDate(),r.deliveryDate());var c=activeCustomer(r.customerId());var b=activeBouquet(r.bouquetId());var e=new Order();e.setCustomer(c);e.setBouquet(b);e.setQuantity(r.quantity());e.setTotalPrice(total(b,r.quantity()));e.setStatus(OrderStatus.NEW);e.setOrderDate(r.orderDate());e.setDeliveryDate(r.deliveryDate());e.setDescription(r.description());e.setPaid(r.paid());e.setArchived(false);e.setOrderNumber(nextNumber());var now=OffsetDateTime.now(clock);e.setCreatedAt(now);e.setUpdatedAt(now);orders.saveAndFlush(e);record(p,"CREATE",e);return view(e);}
 public View update(UUID id,Update r,AuthPrincipal p){var e=find(id);checkVersion(e,r.version());if(e.isArchived())throw bad("Archived orders cannot be edited");if(e.getStatus()==OrderStatus.DELIVERED||e.getStatus()==OrderStatus.CANCELLED){if(e.getStatus()!=r.status()||!Objects.equals(e.getCustomer().getId(),r.customerId())||!Objects.equals(e.getBouquet().getId(),r.bouquetId())||e.getQuantity()!=r.quantity()||!e.getOrderDate().equals(r.orderDate())||!Objects.equals(e.getDeliveryDate(),r.deliveryDate())||!Objects.equals(e.getDescription(),r.description()))throw bad("Finished orders cannot be edited");e.setPaid(r.paid());}else{validateDates(r.orderDate(),r.deliveryDate());if(!allowed(e.getStatus(),r.status()))throw bad("Invalid order status transition");var changedBouquet=!e.getBouquet().getId().equals(r.bouquetId());var changedQuantity=e.getQuantity()!=r.quantity();if(!e.getCustomer().getId().equals(r.customerId()))e.setCustomer(activeCustomer(r.customerId()));if(changedBouquet)e.setBouquet(activeBouquet(r.bouquetId()));if(changedBouquet||changedQuantity)e.setTotalPrice(total(e.getBouquet(),r.quantity()));e.setQuantity(r.quantity());e.setOrderDate(r.orderDate());e.setDeliveryDate(r.deliveryDate());e.setDescription(r.description());e.setStatus(r.status());e.setPaid(r.paid());}e.setUpdatedAt(OffsetDateTime.now(clock));orders.flush();record(p,"UPDATE",e);return view(e);}
 public View archive(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(e.getStatus()!=OrderStatus.DELIVERED&&e.getStatus()!=OrderStatus.CANCELLED)throw bad("Only delivered or cancelled orders can be archived");e.setArchived(true);e.setUpdatedAt(OffsetDateTime.now(clock));orders.flush();record(p,"ARCHIVE",e);return view(e);}
 public View restore(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(!e.isArchived())throw bad("Order is not archived");e.setArchived(false);e.setUpdatedAt(OffsetDateTime.now(clock));orders.flush();record(p,"RESTORE",e);return view(e);}
 public void permanent(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(!e.isArchived())throw bad("Only archived orders can be deleted");var uid=e.getId();audit.record(actor(p),"PERMANENT_DELETE","ORDER",uid,"Archived order permanently deleted");orders.delete(e);orders.flush();}
 private String nextNumber(){Number n=(Number)entityManager.createNativeQuery("select nextval('order_number_seq')").getSingleResult();return "ORD-%06d".formatted(n.longValue());}
 private Customer activeCustomer(UUID id){var e=customers.findById(id).orElseThrow(()->CatalogService.missing("Customer"));if(!e.isActive())throw bad("Inactive customer cannot be used for an order");return e;}
 private Bouquet activeBouquet(UUID id){var e=bouquets.findById(id).orElseThrow(()->CatalogService.missing("Bouquet"));if(!e.isActive())throw bad("Inactive bouquet cannot be used for an order");return e;}
 private Order find(UUID id){return orders.findById(id).orElseThrow(()->CatalogService.missing("Order"));}
 private void checkVersion(Order e,long v){if(e.getVersion()!=v)throw new ApiException(HttpStatus.CONFLICT,"VERSION_CONFLICT","Order version is stale");}
 private void validateDates(LocalDate o,LocalDate d){if(o.isAfter(LocalDate.now(clock)))throw bad("Order date cannot be in the future");if(d!=null&&d.isBefore(o))throw bad("Delivery date cannot precede order date");}
 private static boolean allowed(OrderStatus a,OrderStatus b){return a==b||(a==OrderStatus.NEW&&(b==OrderStatus.CONFIRMED||b==OrderStatus.CANCELLED))||(a==OrderStatus.CONFIRMED&&(b==OrderStatus.IN_DELIVERY||b==OrderStatus.CANCELLED))||(a==OrderStatus.IN_DELIVERY&&(b==OrderStatus.DELIVERED||b==OrderStatus.CANCELLED));}
 private static BigDecimal total(Bouquet b,int q){var t=b.getPrice().multiply(BigDecimal.valueOf(q));if(t.compareTo(new BigDecimal("99999999.99"))>0)throw bad("Order total exceeds maximum");return t;}
 private static View view(Order e){var t=e.getTotalPrice();String cat=t.compareTo(new BigDecimal("3000"))<0?"LOW":t.compareTo(new BigDecimal("5000"))<0?"MEDIUM":"HIGH";return new View(e.getId(),e.getOrderNumber(),e.getCustomer().getId(),e.getCustomer().getFullName(),e.getBouquet().getId(),e.getBouquet().getName(),e.getQuantity(),t,cat,e.getStatus(),e.getOrderDate(),e.getDeliveryDate(),e.getDescription(),e.isPaid(),e.isArchived(),e.getVersion());}
 private void record(AuthPrincipal p,String action,Order e){audit.record(actor(p),action,"ORDER",e.getId(),"Order "+action.toLowerCase(Locale.ROOT));}
 private UserAccount actor(AuthPrincipal p){return users.findById(p.identity().userId()).orElse(null);}
 private static ApiException bad(String m){return new ApiException(HttpStatus.BAD_REQUEST,"BUSINESS_RULE_VIOLATION",m);}
}
