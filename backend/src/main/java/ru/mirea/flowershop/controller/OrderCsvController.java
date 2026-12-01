package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.mirea.flowershop.dto.OrderCsvDtos.Mode;
import ru.mirea.flowershop.dto.OrderCsvDtos.Result;
import ru.mirea.flowershop.dto.OrderDtos.Query;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.OrderCsvService;

@RestController
@RequestMapping("/api/orders")
@SecurityRequirement(name = "bearerAuth")
public class OrderCsvController {
    private final OrderCsvService csv;

    public OrderCsvController(OrderCsvService csv) {
        this.csv = csv;
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> export(@Valid @ModelAttribute @ParameterObject Query query) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("orders.csv").build().toString())
                .body(csv.export(query));
    }

    @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Result preview(@RequestPart MultipartFile file, @RequestParam Mode mode,
                          @AuthenticationPrincipal AuthPrincipal principal) {
        return csv.importFile(file, mode, false, principal);
    }

    @PostMapping(value = "/import/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Result apply(@RequestPart MultipartFile file, @RequestParam Mode mode,
                        @AuthenticationPrincipal AuthPrincipal principal) {
        return csv.importFile(file, mode, true, principal);
    }
}
