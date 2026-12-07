package ru.mirea.flowershop.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.*;
import ru.mirea.flowershop.dto.CatalogDtos.*;
import ru.mirea.flowershop.error.ApiException;
import ru.mirea.flowershop.repository.*;
import ru.mirea.flowershop.security.AuthPrincipal;
import java.math.BigDecimal;
import java.util.*;

@Service
@Transactional
public class CatalogService {
    private final CustomerRepository customers;
    private final BouquetRepository bouquets;
    private final UserAccountRepository users;
    private final AuditService audit;
    public CatalogService(CustomerRepository c, BouquetRepository b, UserAccountRepository u, AuditService a) {
        customers=c;
        bouquets=b;
        users=u;
        audit=a; 
    }

    @Transactional(readOnly=true)
    public List<CustomerView> customers(){
        return customers.findAll().stream().map(CatalogService::view).toList();
    }

    @Transactional(readOnly=true)
    public CustomerView customer(UUID id){
        return view(customers.findById(id).orElseThrow(()->missing("Customer")));
    }
    public CustomerView createCustomer(CustomerRequest r, AuthPrincipal p){
        if(customers.existsByEmailIgnoreCase(r.email()))
            throw conflict("Customer email already exists");
        var e=new Customer();
        apply(e,r);
        customers.save(e);
        record(p,"CREATE","CUSTOMER",e.getId());
        return view(e);
    }
    public CustomerView updateCustomer(UUID id, CustomerRequest r, AuthPrincipal p){
        var e=customers.findById(id).orElseThrow(()->missing("Customer"));
        if(customers.existsByEmailIgnoreCaseAndIdNot(r.email(),id))
            throw conflict("Customer email already exists");
        apply(e,r);
        record(p,"UPDATE","CUSTOMER",id);
        return view(e);
    }
    public CustomerView activeCustomer(UUID id, boolean active, AuthPrincipal p){
        var e=customers.findById(id).orElseThrow(()->missing("Customer"));
        e.setActive(active);
        record(p,active?"ACTIVATE":"DEACTIVATE","CUSTOMER",id);
        return view(e);
    }
    @Transactional(readOnly=true)
    public List<BouquetView> bouquets(){
        return bouquets.findAll().stream().map(CatalogService::view).toList();
    }
    @Transactional(readOnly=true)
    public BouquetView bouquet(UUID id){
        return view(bouquets.findById(id).orElseThrow(()->missing("Bouquet")));
    }
    public BouquetView createBouquet(BouquetRequest r, AuthPrincipal p){
        var e=new Bouquet();
        apply(e,r);
        bouquets.save(e);
        record(p,"CREATE","BOUQUET",e.getId());
        return view(e);
    }
    public BouquetView updateBouquet(UUID id, BouquetRequest r, AuthPrincipal p){
        var e=bouquets.findById(id).orElseThrow(()->missing("Bouquet"));
        apply(e,r); record(p,"UPDATE","BOUQUET",id);
        return view(e);
    }
    public BouquetView activeBouquet(UUID id, boolean active, AuthPrincipal p){
        var e=bouquets.findById(id).orElseThrow(()->missing("Bouquet"));
        e.setActive(active); record(p,active?"ACTIVATE":"DEACTIVATE","BOUQUET",id);
        return view(e);
    }
    private static void apply(Customer e,CustomerRequest r){
        e.setFullName(r.fullName().strip());e.setPhone(r.phone().strip());e.setEmail(r.email().strip());
    }
    private static void apply(Bouquet e,BouquetRequest r){
        e.setName(r.name().strip());e.setDescription(r.description());e.setPrice(r.price());
    }
    private void record(AuthPrincipal p,String action,String type,UUID id){
        audit.record(users.findById(p.identity().userId()).orElse(null),action,type,id,"Catalog record changed");
    }
    private static CustomerView view(Customer e){
        return new CustomerView(e.getId(),e.getFullName(),e.getPhone(),e.getEmail(),e.isActive());
    }
    private static BouquetView view(Bouquet e){
        return new BouquetView(e.getId(),e.getName(),e.getDescription(),e.getPrice(),e.isActive());
    }
    static ApiException missing(String what){
        return new ApiException(HttpStatus.NOT_FOUND,"NOT_FOUND",what+" not found");
    }
    static ApiException conflict(String msg){
        return new ApiException(HttpStatus.CONFLICT,"CONFLICT",msg);
    }
}
