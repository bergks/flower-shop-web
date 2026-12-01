package ru.mirea.flowershop.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ru.mirea.flowershop.domain.*; import ru.mirea.flowershop.dto.OrderDtos.*; import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.filter.OrderSpecifications;
import ru.mirea.flowershop.repository.*; import ru.mirea.flowershop.security.AuthPrincipal;
import java.math.BigDecimal; import java.time.*; import java.util.*;

@Service @Transactional
public class OrderService {
 private static final Map<String, String> SORT_FIELDS = Map.of(
         "orderDate", "orderDate", "totalPrice", "totalPrice", "customerName", "customer.fullName");
 private final OrderRepository orders; private final CustomerRepository customers; private final BouquetRepository bouquets; private final UserAccountRepository users; private final AuditService audit; private final Clock clock;
 @PersistenceContext private EntityManager entityManager;
 public OrderService(OrderRepository o,CustomerRepository c,BouquetRepository b,UserAccountRepository u,AuditService a,Clock cl){orders=o;customers=c;bouquets=b;users=u;audit=a;clock=cl;}
 @Transactional(readOnly = true)
 public PageView list(Query query) {
     var specification = OrderSpecifications.matching(query);
     var pageable = PageRequest.of(query.page() == null ? 0 : query.page(),
             query.size() == null ? 20 : query.size(), listSort(query.sort()));
     // JPA accepts only int offsets. Count first when an offset exceeds that range.
     Page<Order> result;
     if (pageable.getOffset() > Integer.MAX_VALUE) {
         long count = orders.count(specification);
         if (count > pageable.getOffset()) {
             throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Page offset exceeds the supported range");
         }
         result = new PageImpl<>(List.of(), pageable, count);
     } else {
         result = orders.findAll(specification, pageable);
     }
     return new PageView(result.getContent().stream().map(OrderService::view).toList(), result.getNumber(),
             result.getSize(), result.getTotalElements(), result.getTotalPages());
 }

 @Transactional(readOnly = true)
 public List<View> exportRows(Query query) {
     return orders.findAll(OrderSpecifications.matching(query), listSort(query.sort())).stream()
             .map(OrderService::view).toList();
 }

 private static Sort listSort(String sort) {
     if (sort == null) {
         return Sort.by(Sort.Direction.DESC, "orderDate").and(Sort.by("id"));
     }
     var parts = sort.split(",", -1);
     if (parts.length != 2 || !SORT_FIELDS.containsKey(parts[0].strip())
             || Sort.Direction.fromOptionalString(parts[1].strip()).isEmpty()) {
         throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST",
                 "sort must use orderDate, totalPrice or customerName followed by asc or desc");
     }
     return Sort.by(Sort.Direction.fromString(parts[1].strip()), SORT_FIELDS.get(parts[0].strip()))
             .and(Sort.by("id"));
 }
 @Transactional(readOnly=true) public View get(UUID id){return view(find(id));}

 @Transactional(readOnly = true)
 public TagView tags(UUID id) {
     return tagView(findWithTags(id));
 }

 public TagView changeTag(UUID id, TagChange request, boolean add, AuthPrincipal principal) {
     var order = findWithTags(id);
     checkVersion(order, request.version());
     if (order.isArchived() || finished(order)) {
         throw bad("Tags of archived or finished orders are read-only");
     }
     boolean changed = add ? order.getTags().add(request.tag()) : order.getTags().remove(request.tag());
     if (changed) {
         order.setUpdatedAt(OffsetDateTime.now(clock));
         try {
             orders.flush();
         } catch (OptimisticLockingFailureException exception) {
             throw versionConflict();
         }
     }
     String description = add
             ? (changed ? "Order tag added" : "Order tag already present")
             : (changed ? "Order tag removed" : "Order tag already absent");
     audit.record(actor(principal), add ? "ADD_TAG" : "REMOVE_TAG", "ORDER", order.getId(), description);
     return tagView(order);
 }

 public long changeStatus(UUID id, long version, OrderStatus status, AuthPrincipal principal) {
     var order = find(id);
     checkVersion(order, version);
     if (order.isArchived()) {
         throw bad("Archived orders cannot be edited");
     }
     validateStatusTransition(order.getStatus(), status);
     if (order.getStatus() != status) {
         order.setStatus(status);
         order.setUpdatedAt(OffsetDateTime.now(clock));
         orders.flush();
     }
     record(principal, "CHANGE_STATUS", order);
     return order.getVersion();
 }

 private static TagView tagView(Order order) {
     return new TagView(order.getTags().stream().sorted().toList(), order.getVersion());
 }

 private Order findWithTags(UUID id) {
     return orders.findWithTagsById(id).orElseThrow(() -> CatalogService.missing("Order"));
 }

 private static boolean finished(Order order) {
     return order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED;
 }
 public View create(Create request, AuthPrincipal principal) {
     return saveNew(prepareCreate(request), principal);
 }

 Order prepareCreate(Create request) {
     validateDates(request.orderDate(), request.deliveryDate());
     var customer = activeCustomer(request.customerId());
     var bouquet = activeBouquet(request.bouquetId());
     var order = new Order();
     order.setCustomer(customer);
     order.setBouquet(bouquet);
     order.setQuantity(request.quantity());
     order.setTotalPrice(total(bouquet, request.quantity()));
     order.setStatus(OrderStatus.NEW);
     order.setOrderDate(request.orderDate());
     order.setDeliveryDate(request.deliveryDate());
     order.setDescription(request.description());
     order.setPaid(request.paid());
     return order;
 }

 View saveNew(Order order, AuthPrincipal principal) {
     order.setOrderNumber(nextNumber());
     var now = OffsetDateTime.now(clock);
     order.setCreatedAt(now);
     order.setUpdatedAt(now);
     orders.saveAndFlush(order);
     record(principal, "CREATE", order);
     return view(order);
 }

 public View update(UUID id, Update request, AuthPrincipal principal) {
     var order = find(id);
     return saveUpdate(order, request, prepareUpdate(order, request), principal);
 }

 record UpdateValues(Customer customer, Bouquet bouquet, BigDecimal totalPrice) {}

 UpdateValues prepareUpdate(Order order, Update request) {
     checkVersion(order, request.version());
     if (order.isArchived()) {
         throw bad("Archived orders cannot be edited");
     }
     boolean customerChanged = !order.getCustomer().getId().equals(request.customerId());
     boolean bouquetChanged = !order.getBouquet().getId().equals(request.bouquetId());
     boolean quantityChanged = order.getQuantity() != request.quantity();
     if (finished(order)) {
         if (customerChanged || bouquetChanged || quantityChanged || order.getStatus() != request.status()
                 || !order.getOrderDate().equals(request.orderDate())
                 || !Objects.equals(order.getDeliveryDate(), request.deliveryDate())
                 || !Objects.equals(order.getDescription(), request.description())) {
             throw bad("Finished orders cannot be edited");
         }
         return new UpdateValues(order.getCustomer(), order.getBouquet(), order.getTotalPrice());
     }
     validateDates(request.orderDate(), request.deliveryDate());
     validateStatusTransition(order.getStatus(), request.status());
     var customer = customerChanged ? activeCustomer(request.customerId()) : order.getCustomer();
     var bouquet = bouquetChanged ? activeBouquet(request.bouquetId()) : order.getBouquet();
     var price = bouquetChanged || quantityChanged ? total(bouquet, request.quantity()) : order.getTotalPrice();
     return new UpdateValues(customer, bouquet, price);
 }

 View saveUpdate(Order order, Update request, UpdateValues values, AuthPrincipal principal) {
     order.setCustomer(values.customer());
     order.setBouquet(values.bouquet());
     order.setTotalPrice(values.totalPrice());
     order.setQuantity(request.quantity());
     order.setStatus(request.status());
     order.setOrderDate(request.orderDate());
     order.setDeliveryDate(request.deliveryDate());
     order.setDescription(request.description());
     order.setPaid(request.paid());
     order.setUpdatedAt(OffsetDateTime.now(clock));
     orders.flush();
     record(principal, "UPDATE", order);
     return view(order);
 }
 public View archive(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(!finished(e))throw bad("Only delivered or cancelled orders can be archived");e.setArchived(true);e.setUpdatedAt(OffsetDateTime.now(clock));orders.flush();record(p,"ARCHIVE",e);return view(e);}
 public View restore(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(!e.isArchived())throw bad("Order is not archived");e.setArchived(false);e.setUpdatedAt(OffsetDateTime.now(clock));orders.flush();record(p,"RESTORE",e);return view(e);}
 public void permanent(UUID id,long version,AuthPrincipal p){var e=find(id);checkVersion(e,version);if(!e.isArchived())throw bad("Only archived orders can be deleted");var uid=e.getId();audit.record(actor(p),"PERMANENT_DELETE","ORDER",uid,"Archived order permanently deleted");orders.delete(e);orders.flush();}
 private String nextNumber(){Number n=(Number)entityManager.createNativeQuery("select nextval('order_number_seq')").getSingleResult();return "ORD-%06d".formatted(n.longValue());}
 private Customer activeCustomer(UUID id){var e=customers.findById(id).orElseThrow(()->CatalogService.missing("Customer"));if(!e.isActive())throw bad("Inactive customer cannot be used for an order");return e;}
 private Bouquet activeBouquet(UUID id){var e=bouquets.findById(id).orElseThrow(()->CatalogService.missing("Bouquet"));if(!e.isActive())throw bad("Inactive bouquet cannot be used for an order");return e;}
 private Order find(UUID id){return orders.findById(id).orElseThrow(()->CatalogService.missing("Order"));}
 private void checkVersion(Order e,long v){if(e.getVersion()!=v)throw versionConflict();}
 private static ApiException versionConflict() {
     return new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "Order version is stale");
 }
 private void validateDates(LocalDate o,LocalDate d){if(o.isAfter(LocalDate.now(clock)))throw bad("Order date cannot be in the future");if(d!=null&&d.isBefore(o))throw bad("Delivery date cannot precede order date");}
 private static boolean allowed(OrderStatus a,OrderStatus b){return a==b||(a==OrderStatus.NEW&&(b==OrderStatus.CONFIRMED||b==OrderStatus.CANCELLED))||(a==OrderStatus.CONFIRMED&&(b==OrderStatus.IN_DELIVERY||b==OrderStatus.CANCELLED))||(a==OrderStatus.IN_DELIVERY&&(b==OrderStatus.DELIVERED||b==OrderStatus.CANCELLED));}
 private static void validateStatusTransition(OrderStatus current, OrderStatus requested) {
     if (!allowed(current, requested)) {
         throw bad("Invalid order status transition");
     }
 }
 private static BigDecimal total(Bouquet b,int q){var t=b.getPrice().multiply(BigDecimal.valueOf(q));if(t.compareTo(new BigDecimal("99999999.99"))>0)throw bad("Order total exceeds maximum");return t;}
 private static View view(Order order) {
     var price = order.getTotalPrice();
     return new View(order.getId(), order.getOrderNumber(), order.getCustomer().getId(), order.getCustomer().getFullName(),
             order.getBouquet().getId(), order.getBouquet().getName(), order.getQuantity(), price,
             AmountCategory.fromPrice(price).name(), order.getStatus(), order.getOrderDate(), order.getDeliveryDate(),
             order.getDescription(), order.isPaid(), order.isArchived(), order.getVersion(), order.getCreatedAt(), order.getUpdatedAt());
 }
 private void record(AuthPrincipal p,String action,Order e){audit.record(actor(p),action,"ORDER",e.getId(),"Order "+action.toLowerCase(Locale.ROOT));}
 private UserAccount actor(AuthPrincipal p){return users.findById(p.identity().userId()).orElse(null);}
 private static ApiException bad(String m){return new ApiException(HttpStatus.BAD_REQUEST,"BUSINESS_RULE_VIOLATION",m);}
}
