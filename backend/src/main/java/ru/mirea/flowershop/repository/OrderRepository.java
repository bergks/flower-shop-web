package ru.mirea.flowershop.repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.mirea.flowershop.domain.*;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.Optional;
import java.util.List;
public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {
    @Override
    @EntityGraph(attributePaths = {"customer", "bouquet"})
    Page<Order> findAll(Specification<Order> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"customer", "bouquet"})
    List<Order> findAll(Specification<Order> specification, Sort sort);

    Optional<Order> findByOrderNumber(String orderNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findLockedById(UUID id);

    @EntityGraph(attributePaths = "tags")
    Optional<Order> findWithTagsById(UUID id);

    @Query("""
            select count(o) as totalOrders,
                   count(case when o.archived = true then 1 else null end) as archivedOrders,
                   count(case when o.paid = true then 1 else null end) as paidOrders,
                   sum(o.totalPrice) as totalPrice,
                   min(o.totalPrice) as minPrice,
                   max(o.totalPrice) as maxPrice,
                   sum(case when o.status = :delivered then o.totalPrice else null end) as deliveredRevenue,
                   count(case when o.totalPrice < :mediumMin then 1 else null end) as lowCount,
                   count(case when o.totalPrice >= :mediumMin and o.totalPrice < :highMin then 1 else null end) as mediumCount,
                   count(case when o.totalPrice >= :highMin then 1 else null end) as highCount
            from Order o
            """)
    AnalyticsTotals analyticsTotals(@Param("delivered") OrderStatus delivered,
                                    @Param("mediumMin") BigDecimal mediumMin,
                                    @Param("highMin") BigDecimal highMin);

    @Query("""
            select o.status as status, count(o) as count
            from Order o
            group by o.status
            """)
    List<StatusTotal> analyticsByStatus();

    @Query("""
            select c.id as id, c.fullName as name, count(o) as count
            from Order o join o.customer c
            group by c.id, c.fullName
            order by count(o) desc, c.id
            """)
    List<RelatedTotal> analyticsByCustomer();

    @Query("""
            select b.id as id, b.name as name, count(o) as count
            from Order o join o.bouquet b
            group by b.id, b.name
            order by count(o) desc, b.id
            """)
    List<RelatedTotal> analyticsByBouquet();

    @Query("""
            select b.id as id, b.name as name, count(o) as count
            from Order o join o.bouquet b
            where o.status <> :cancelled
            group by b.id, b.name
            order by count(o) desc, b.id
            """)
    List<RelatedTotal> analyticsMostPopularBouquet(@Param("cancelled") OrderStatus cancelled, Pageable limit);

    interface AnalyticsTotals {
        long getTotalOrders();
        long getArchivedOrders();
        long getPaidOrders();
        BigDecimal getTotalPrice();
        BigDecimal getMinPrice();
        BigDecimal getMaxPrice();
        BigDecimal getDeliveredRevenue();
        long getLowCount();
        long getMediumCount();
        long getHighCount();
    }

    interface StatusTotal {
        OrderStatus getStatus();
        long getCount();
    }

    interface RelatedTotal {
        UUID getId();
        String getName();
        long getCount();
    }

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from Order o where o.id = :id and o.version = :version and o.archived = true")
    int deleteArchived(UUID id, long version);
}
