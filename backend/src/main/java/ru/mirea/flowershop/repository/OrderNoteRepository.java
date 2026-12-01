package ru.mirea.flowershop.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.flowershop.domain.*;
import java.util.UUID;
public interface OrderNoteRepository extends JpaRepository<OrderNote, UUID> {}
