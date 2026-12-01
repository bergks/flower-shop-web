package ru.mirea.flowershop.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.flowershop.domain.*;
import java.util.UUID;
public interface OrderRepository extends JpaRepository<Order, UUID> {
    java.util.List<Order> findByArchivedFalse();
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from Order o where o.id = :id and o.version = :version and o.archived = true")
    int deleteArchived(UUID id, long version);
}
