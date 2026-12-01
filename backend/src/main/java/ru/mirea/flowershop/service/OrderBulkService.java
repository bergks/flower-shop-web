package ru.mirea.flowershop.service;

import jakarta.persistence.OptimisticLockException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ru.mirea.flowershop.dto.OrderDtos.BulkItem;
import ru.mirea.flowershop.dto.OrderDtos.BulkItemResult;
import ru.mirea.flowershop.dto.OrderDtos.BulkRequest;
import ru.mirea.flowershop.dto.OrderDtos.BulkResult;
import ru.mirea.flowershop.dto.OrderDtos.TagChange;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.util.HashSet;
import java.util.UUID;

import static ru.mirea.flowershop.dto.OrderDtos.BulkOperation.*;

@Service
public class OrderBulkService {
    private static final Logger log = LoggerFactory.getLogger(OrderBulkService.class);

    private final OrderService orders;
    private final TransactionTemplate itemTransaction;

    public OrderBulkService(OrderService orders, PlatformTransactionManager transactions) {
        this.orders = orders;
        this.itemTransaction = new TransactionTemplate(transactions);
        itemTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public BulkResult execute(BulkRequest request, AuthPrincipal principal) {
        validateRequest(request);
        var results = request.items().stream().map(item -> executeItem(request, item, principal)).toList();
        int succeeded = (int) results.stream().filter(BulkItemResult::success).count();
        return new BulkResult(results.size(), succeeded, results.size() - succeeded, results);
    }

    private BulkItemResult executeItem(BulkRequest request, BulkItem item, AuthPrincipal principal) {
        var id = item.id();
        try {
            long version = itemTransaction.execute(transaction -> switch (request.operation()) {
                case ARCHIVE -> orders.archive(id, item.version(), principal).version();
                case RESTORE -> orders.restore(id, item.version(), principal).version();
                case CHANGE_STATUS -> orders.changeStatus(id, item.version(), request.status(), principal);
                case ADD_TAG, REMOVE_TAG -> orders.changeTag(id, new TagChange(request.tag(), item.version()),
                        request.operation() == ADD_TAG, principal).version();
            });
            return new BulkItemResult(id, true, null, null, version);
        } catch (ApiException exception) {
            return failure(id, exception.code(), exception.getMessage());
        } catch (OptimisticLockingFailureException | OptimisticLockException exception) {
            return failure(id, "VERSION_CONFLICT", "Order version is stale");
        } catch (DataIntegrityViolationException exception) {
            return failure(id, "CONFLICT", "The operation conflicts with current data");
        } catch (RuntimeException exception) {
            log.error("Bulk operation {} failed for order {}", request.operation(), id, exception);
            return failure(id, "INTERNAL_ERROR", "Could not process the order");
        }
    }

    private static void validateRequest(BulkRequest request) {
        if (request.operation() == CHANGE_STATUS && request.status() == null) {
            throw invalidRequest("status is required for CHANGE_STATUS");
        }
        if ((request.operation() == ADD_TAG || request.operation() == REMOVE_TAG) && request.tag() == null) {
            throw invalidRequest("tag is required for ADD_TAG and REMOVE_TAG");
        }
        var ids = new HashSet<UUID>();
        for (var item : request.items()) {
            if (!ids.add(item.id())) {
                throw invalidRequest("Each order id can appear only once");
            }
        }
    }

    private static ApiException invalidRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message);
    }

    private static BulkItemResult failure(UUID id, String code, String message) {
        return new BulkItemResult(id, false, code, message, null);
    }
}
