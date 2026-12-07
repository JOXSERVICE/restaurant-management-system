package com.restaurant.web;

import com.restaurant.dto.ApiDtos.CustomerResponse;
import com.restaurant.repository.CustomerRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
    private final CustomerRepository customerRepository;
    public CustomerController(CustomerRepository customerRepository) { this.customerRepository = customerRepository; }
    @GetMapping
    public List<CustomerResponse> all() {
        return customerRepository.findAll().stream()
                .map(customer -> new CustomerResponse(customer.getCustomerID(), customer.getName())).toList();
    }
}
