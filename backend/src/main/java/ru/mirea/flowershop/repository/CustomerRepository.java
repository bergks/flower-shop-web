package ru.mirea.flowershop.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.mirea.flowershop.domain.*;
import java.util.UUID;
public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
}
