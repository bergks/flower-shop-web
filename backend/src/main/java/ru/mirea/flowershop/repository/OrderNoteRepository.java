package ru.mirea.flowershop.repository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.flowershop.domain.OrderNote;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface OrderNoteRepository extends JpaRepository<OrderNote, UUID> {
    @EntityGraph(attributePaths = "author")
    List<OrderNote> findAllByOrderIdOrderByPinnedDescCreatedAtDescIdAsc(UUID orderId);

    Optional<OrderNote> findByIdAndOrderId(UUID id, UUID orderId);
}
