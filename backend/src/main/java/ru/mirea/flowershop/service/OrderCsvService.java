package ru.mirea.flowershop.service;

import jakarta.persistence.OptimisticLockException;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.flowershop.domain.OrderStatus;
import ru.mirea.flowershop.dto.OrderCsvDtos.*;
import ru.mirea.flowershop.dto.OrderDtos.Create;
import ru.mirea.flowershop.dto.OrderDtos.Query;
import ru.mirea.flowershop.dto.OrderDtos.Update;
import ru.mirea.flowershop.dto.OrderDtos.View;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.OrderRepository;
import ru.mirea.flowershop.security.AuthPrincipal;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

@Service
public class OrderCsvService {
    private static final Logger log = LoggerFactory.getLogger(OrderCsvService.class);
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_ROWS = 1000;
    private static final String[] HEADERS = {"orderNumber", "customerId", "customerName", "bouquetId", "bouquetName",
            "quantity", "orderDate", "deliveryDate", "status", "paid", "description", "totalPrice",
            "amountCategory", "archived", "version"};
    private static final List<String> REQUIRED = List.of("customerId", "bouquetId", "quantity", "orderDate");
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder().setDelimiter(';').get();

    private final OrderService orders;
    private final OrderRepository repository;
    private final Validator validator;
    private final TransactionTemplate previewTransaction;
    private final TransactionTemplate applyTransaction;

    public OrderCsvService(OrderService orders, OrderRepository repository, Validator validator,
                           PlatformTransactionManager transactions) {
        this.orders = orders;
        this.repository = repository;
        this.validator = validator;
        previewTransaction = new TransactionTemplate(transactions);
        previewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        previewTransaction.setReadOnly(true);
        applyTransaction = new TransactionTemplate(transactions);
        applyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public byte[] export(Query query) {
        var rows = orders.exportRows(query);
        var output = new StringWriter();
        output.write('\uFEFF');
        try (var printer = new CSVPrinter(output, FORMAT.builder().setHeader(HEADERS).get())) {
            for (var row : rows) {
                printer.printRecord(protect(row.orderNumber()), row.customerId(), protect(row.customerName()),
                        row.bouquetId(), protect(row.bouquetName()), row.quantity(), row.orderDate(), row.deliveryDate(),
                        row.status(), row.paid(), protect(row.description()), row.totalPrice().toPlainString(),
                        row.amountCategory(), row.archived(), row.version());
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return output.toString().getBytes(StandardCharsets.UTF_8);
    }

    public Result importFile(MultipartFile file, Mode mode, boolean apply, AuthPrincipal principal) {
        var inputs = readFile(file);
        var seen = new HashSet<String>();
        var duplicates = new HashSet<String>();
        for (var input : inputs) {
            if (input.orderNumber() != null && !seen.add(input.orderNumber())) {
                duplicates.add(input.orderNumber());
            }
        }
        var results = new ArrayList<RowResult>(inputs.size());
        var assignedNumbers = new HashSet<String>();
        for (var input : inputs) {
            var result = process(input, mode, duplicates, assignedNumbers, apply, principal);
            results.add(result);
            if (apply && result.action() == Action.CREATE) {
                assignedNumbers.add(result.orderNumber());
            }
        }
        int created = (int) results.stream().filter(row -> row.action() == Action.CREATE).count();
        int updated = (int) results.stream().filter(row -> row.action() == Action.UPDATE).count();
        return new Result(results.size(), created, updated, results.size() - created - updated, results);
    }

    private RowResult process(Input input, Mode mode, Set<String> duplicates, Set<String> assignedNumbers,
                              boolean apply, AuthPrincipal principal) {
        var errors = new ArrayList<>(input.errors());
        if (input.orderNumber() != null && duplicates.contains(input.orderNumber())) {
            errors.add(new RowError("orderNumber", "DUPLICATE_ORDER_NUMBER", "Order number is repeated in the file"));
        }
        if (!errors.isEmpty()) {
            return failed(input, errors);
        }
        try {
            var transaction = apply ? applyTransaction : previewTransaction;
            boolean lookup = input.orderNumber() != null && !assignedNumbers.contains(input.orderNumber());
            return transaction.execute(status -> prepareOrApply(input, mode, lookup, apply, principal));
        } catch (ApiException exception) {
            String field = "VERSION_CONFLICT".equals(exception.code()) ? "version" : null;
            return failed(input, List.of(new RowError(field, exception.code(), exception.getMessage())));
        } catch (OptimisticLockingFailureException | OptimisticLockException exception) {
            return failed(input, List.of(new RowError("version", "VERSION_CONFLICT", "Order version is stale")));
        } catch (DataIntegrityViolationException exception) {
            return failed(input, List.of(new RowError(null, "CONFLICT", "The operation conflicts with current data")));
        } catch (RuntimeException exception) {
            log.error("CSV import failed for record {}", input.row(), exception);
            return failed(input, List.of(new RowError(null, "INTERNAL_ERROR", "Could not process the order")));
        }
    }

    private RowResult prepareOrApply(Input input, Mode mode, boolean lookup, boolean apply, AuthPrincipal principal) {
        var existing = lookup ? repository.findByOrderNumber(input.orderNumber()).orElse(null) : null;
        var data = input.data();
        if (existing == null) {
            if (data.status() != null && data.status() != OrderStatus.NEW) {
                return failed(input, List.of(new RowError("status", "BUSINESS_RULE_VIOLATION", "New orders must have status NEW")));
            }
            boolean paid = Boolean.TRUE.equals(data.paid());
            var request = new Create(data.customerId(), data.bouquetId(), data.quantity(), data.orderDate(),
                    data.deliveryDate(), data.description(), paid);
            var errors = validate(request);
            if (!errors.isEmpty()) {
                return failed(input, errors);
            }
            var order = orders.prepareCreate(request);
            var saved = apply ? orders.saveNew(order, principal) : null;
            return succeeded(input, Action.CREATE, saved, null, OrderStatus.NEW, paid, data.description());
        }
        if (mode == Mode.CREATE_ONLY) {
            return failed(input, List.of(new RowError("orderNumber", "ORDER_ALREADY_EXISTS", "Order number already exists")));
        }
        var status = data.status() == null ? existing.getStatus() : data.status();
        boolean paid = data.paid() == null ? existing.isPaid() : data.paid();
        // CSV has one representation for null and the empty string. Preserve existing empty descriptions.
        var description = data.description() == null && "".equals(existing.getDescription()) ? "" : data.description();
        var request = new Update(data.customerId(), data.bouquetId(), data.quantity(), data.orderDate(),
                data.deliveryDate(), description, status, paid, data.version());
        var errors = validate(request);
        if (!errors.isEmpty()) {
            return failed(input, errors);
        }
        var changes = orders.prepareUpdate(existing, request);
        var saved = apply ? orders.saveUpdate(existing, request, changes, principal) : null;
        return succeeded(input, Action.UPDATE, saved, existing.getId(), status, paid, description);
    }

    private List<RowError> validate(Object request) {
        return validator.validate(request).stream()
                .sorted(Comparator.comparing(error -> error.getPropertyPath().toString()))
                .map(error -> new RowError(error.getPropertyPath().toString(), "VALIDATION_FAILED", error.getMessage()))
                .toList();
    }

    private static RowResult succeeded(Input input, Action action, View saved, UUID existingId,
                                       OrderStatus status, boolean paid, String description) {
        var data = input.data();
        Long version = saved == null ? data.version() : Long.valueOf(saved.version());
        var normalized = new RowData(data.customerId(), data.bouquetId(), data.quantity(), data.orderDate(),
                data.deliveryDate(), status, paid, description, version);
        return new RowResult(input.row(), action, saved == null ? existingId : saved.id(),
                saved == null ? input.orderNumber() : saved.orderNumber(), normalized, List.of());
    }

    private static RowResult failed(Input input, List<RowError> errors) {
        return new RowResult(input.row(), Action.ERROR, null, input.orderNumber(), input.data(), errors);
    }

    private static List<Input> readFile(MultipartFile file) {
        if (file.isEmpty()) {
            throw invalidFile("CSV file is empty");
        }
        if (file.getSize() > MAX_BYTES) {
            throw invalidFile("CSV file cannot exceed 5 MB");
        }
        try (var stream = file.getInputStream()) {
            var bytes = stream.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw invalidFile("CSV file cannot exceed 5 MB");
            }
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            try (var parser = CSVParser.builder().setReader(new StringReader(text)).setFormat(FORMAT).get()) {
                var records = parser.iterator();
                if (!records.hasNext()) {
                    throw invalidFile("CSV header is missing");
                }
                var header = records.next();
                var columns = parseHeader(header);
                var inputs = new ArrayList<Input>();
                while (records.hasNext()) {
                    if (inputs.size() == MAX_ROWS) {
                        throw invalidFile("CSV file cannot contain more than 1000 data records");
                    }
                    inputs.add(parseRow(records.next(), columns));
                }
                if (inputs.isEmpty()) {
                    throw invalidFile("CSV file contains no data records");
                }
                return inputs;
            }
        } catch (IOException | UncheckedIOException exception) {
            throw invalidFile("Invalid CSV syntax or UTF-8 encoding");
        }
    }

    private static Map<String, Integer> parseHeader(CSVRecord header) {
        var columns = new HashMap<String, Integer>();
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).strip();
            if (!Arrays.asList(HEADERS).contains(name) || columns.putIfAbsent(name, i) != null) {
                throw invalidFile("CSV header contains unknown, blank or duplicate columns");
            }
        }
        if (!columns.keySet().containsAll(REQUIRED)) {
            throw invalidFile("CSV header must contain customerId, bouquetId, quantity and orderDate");
        }
        return columns;
    }

    private static Input parseRow(CSVRecord record, Map<String, Integer> columns) {
        var errors = new ArrayList<RowError>();
        var row = new Cells(record, columns, errors);
        String number = row.read("orderNumber", false, value -> {
            String decoded = unprotect(value);
            if (decoded.length() > 50 || decoded.indexOf(0) >= 0) {
                throw new IllegalArgumentException();
            }
            return decoded;
        });
        if (record.size() != columns.size()) {
            errors.add(new RowError(null, "INVALID_COLUMN_COUNT", "Record has a different number of columns than the header"));
        }
        Long version = row.read("version", false, Long::valueOf);
        if (version != null && version < 0) {
            errors.add(new RowError("version", "INVALID_VALUE", "Version must be non-negative"));
        }
        String description = unprotect(row.cell("description"));
        if (description != null && description.indexOf(0) >= 0) {
            errors.add(new RowError("description", "INVALID_VALUE", "Description contains a null character"));
        }
        var data = new RowData(row.read("customerId", true, OrderCsvService::uuid),
                row.read("bouquetId", true, OrderCsvService::uuid), row.read("quantity", true, Integer::valueOf),
                row.read("orderDate", true, OrderCsvService::date), row.read("deliveryDate", false, OrderCsvService::date),
                row.read("status", false, OrderStatus::valueOf), row.read("paid", false, OrderCsvService::parseBoolean),
                description, version);
        return new Input(record.getRecordNumber(), number, data, errors);
    }

    private static UUID uuid(String text) {
        var value = UUID.fromString(text);
        if (!value.toString().equalsIgnoreCase(text)) {
            throw new IllegalArgumentException();
        }
        return value;
    }

    private static LocalDate date(String text) {
        if (text.length() != 10) {
            throw new IllegalArgumentException();
        }
        var value = LocalDate.parse(text);
        if (value.getYear() < 1) {
            throw new IllegalArgumentException();
        }
        return value;
    }

    private static boolean parseBoolean(String text) {
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException();
        };
    }

    private static String protect(String value) {
        return value != null && (value.startsWith("'") || formulaPrefix(value)) ? "'" + value : value;
    }

    private static String unprotect(String value) {
        if (value != null && value.startsWith("'")) {
            String remainder = value.substring(1);
            if (remainder.startsWith("'") || formulaPrefix(remainder)) {
                return remainder;
            }
        }
        return value;
    }

    private static boolean formulaPrefix(String text) {
        if (text.isEmpty()) {
            return false;
        }
        String stripped = text.stripLeading();
        return "\t\r\n".indexOf(text.charAt(0)) >= 0
                || !stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0;
    }

    private static ApiException invalidFile(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CSV", message);
    }

    private record Input(long row, String orderNumber, RowData data, List<RowError> errors) {}

    private record Cells(CSVRecord record, Map<String, Integer> columns, List<RowError> errors) {
        String cell(String name) {
            Integer index = columns.get(name);
            if (index == null || index >= record.size()) {
                return null;
            }
            String value = record.get(index);
            return value.isEmpty() ? null : value;
        }

        <T> T read(String name, boolean required, Function<String, T> convert) {
            String text = cell(name);
            if (text == null || text.isBlank()) {
                if (required) {
                    errors.add(new RowError(name, "REQUIRED_FIELD", "Field is required"));
                }
                return null;
            }
            try {
                return convert.apply(text.strip());
            } catch (IllegalArgumentException | java.time.DateTimeException exception) {
                errors.add(new RowError(name, "INVALID_VALUE", "Invalid value for " + name));
                return null;
            }
        }
    }
}
