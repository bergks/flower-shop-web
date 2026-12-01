package ru.mirea.flowershop.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import ru.mirea.flowershop.dto.CatalogDtos.*;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.service.CatalogService;
import java.util.List;
import java.util.UUID;

@RestController @RequestMapping("/api") @SecurityRequirement(name="bearerAuth")
public class CatalogController {
 private final CatalogService service; public CatalogController(CatalogService s){service=s;}
 @GetMapping("/customers") public List<CustomerView> customers(){return service.customers();}
 @GetMapping("/customers/{id}") public CustomerView customer(@PathVariable UUID id){return service.customer(id);}
 @PostMapping("/customers") @PreAuthorize("hasRole('ADMIN')") public CustomerView createCustomer(@Valid @RequestBody CustomerRequest r,@AuthenticationPrincipal AuthPrincipal p){return service.createCustomer(r,p);}
 @PutMapping("/customers/{id}") @PreAuthorize("hasRole('ADMIN')") public CustomerView updateCustomer(@PathVariable UUID id,@Valid @RequestBody CustomerRequest r,@AuthenticationPrincipal AuthPrincipal p){return service.updateCustomer(id,r,p);}
 @PostMapping("/customers/{id}/activate") @PreAuthorize("hasRole('ADMIN')") public CustomerView activateCustomer(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){return service.activeCustomer(id,true,p);}
 @PostMapping("/customers/{id}/deactivate") @PreAuthorize("hasRole('ADMIN')") public CustomerView deactivateCustomer(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){return service.activeCustomer(id,false,p);}
 @GetMapping("/bouquets") public List<BouquetView> bouquets(){return service.bouquets();}
 @GetMapping("/bouquets/{id}") public BouquetView bouquet(@PathVariable UUID id){return service.bouquet(id);}
 @PostMapping("/bouquets") @PreAuthorize("hasRole('ADMIN')") public BouquetView createBouquet(@Valid @RequestBody BouquetRequest r,@AuthenticationPrincipal AuthPrincipal p){return service.createBouquet(r,p);}
 @PutMapping("/bouquets/{id}") @PreAuthorize("hasRole('ADMIN')") public BouquetView updateBouquet(@PathVariable UUID id,@Valid @RequestBody BouquetRequest r,@AuthenticationPrincipal AuthPrincipal p){return service.updateBouquet(id,r,p);}
 @PostMapping("/bouquets/{id}/activate") @PreAuthorize("hasRole('ADMIN')") public BouquetView activateBouquet(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){return service.activeBouquet(id,true,p);}
 @PostMapping("/bouquets/{id}/deactivate") @PreAuthorize("hasRole('ADMIN')") public BouquetView deactivateBouquet(@PathVariable UUID id,@AuthenticationPrincipal AuthPrincipal p){return service.activeBouquet(id,false,p);}
}
