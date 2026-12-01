package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement; import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import ru.mirea.flowershop.service.OrderBulkService;
import org.springframework.security.access.prepost.PreAuthorize; import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*; import ru.mirea.flowershop.dto.OrderDtos.*; import ru.mirea.flowershop.security.AuthPrincipal; import ru.mirea.flowershop.service.OrderService;
import java.util.*;
@RestController @RequestMapping("/api/orders") @SecurityRequirement(name="bearerAuth")
public class OrderController {
 private final OrderService service;
 private final OrderBulkService bulk;

 public OrderController(OrderService service, OrderBulkService bulk) {
     this.service = service;
     this.bulk = bulk;
 }
 @GetMapping
 public PageView list(@Valid @ModelAttribute @ParameterObject Query query) {
     return service.list(query);
 }
 @GetMapping("/{id}") public View get(@PathVariable UUID id){return service.get(id);}
 @PostMapping @PreAuthorize("hasAnyRole('ADMIN','MANAGER')") public View create(@Valid @RequestBody Create r,@AuthenticationPrincipal AuthPrincipal p){return service.create(r,p);}
 @PutMapping("/{id}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')") public View update(@PathVariable UUID id,@Valid @RequestBody Update r,@AuthenticationPrincipal AuthPrincipal p){return service.update(id,r,p);}
 @DeleteMapping("/{id}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')") public View archive(@PathVariable UUID id,@RequestParam long version,@AuthenticationPrincipal AuthPrincipal p){return service.archive(id,version,p);}
 @PostMapping("/{id}/restore") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')") public View restore(@PathVariable UUID id,@RequestParam long version,@AuthenticationPrincipal AuthPrincipal p){return service.restore(id,version,p);}
 @DeleteMapping("/{id}/permanent") @PreAuthorize("hasRole('ADMIN')") public void permanent(@PathVariable UUID id,@RequestParam long version,@AuthenticationPrincipal AuthPrincipal p){service.permanent(id,version,p);}

 @GetMapping("/{id}/tags")
 public TagView tags(@PathVariable UUID id) {
     return service.tags(id);
 }

 @PostMapping("/{id}/tags")
 @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
 public TagView addTag(@PathVariable UUID id, @Valid @RequestBody TagChange request,
                       @AuthenticationPrincipal AuthPrincipal principal) {
     return service.changeTag(id, request, true, principal);
 }

 @DeleteMapping("/{id}/tags")
 @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
 public TagView removeTag(@PathVariable UUID id, @Valid @ModelAttribute @ParameterObject TagChange request,
                          @AuthenticationPrincipal AuthPrincipal principal) {
     return service.changeTag(id, request, false, principal);
 }

 @PostMapping("/bulk")
 @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
 public BulkResult bulk(@Valid @RequestBody BulkRequest request, @AuthenticationPrincipal AuthPrincipal principal) {
     return bulk.execute(request, principal);
 }
}
