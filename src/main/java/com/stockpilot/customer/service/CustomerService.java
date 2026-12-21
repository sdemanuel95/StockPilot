package com.stockpilot.customer.service;

import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.web.CreateCustomerRequest;
import com.stockpilot.customer.web.UpdateCustomerRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public Customer create(CreateCustomerRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (customerRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateCustomerEmailException(normalizedEmail);
        }
        Customer customer = Customer.create(request.name(), request.email(), request.phone());
        return customerRepository.save(customer);
    }

    @Transactional(readOnly = true)
    public Customer getById(UUID id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException(id.toString()));
    }

    @Transactional(readOnly = true)
    public Page<Customer> list(Pageable pageable) {
        return customerRepository.findAll(pageable);
    }

    @Transactional
    public Customer update(UUID id, UpdateCustomerRequest request) {
        Customer customer = getById(id);
        String normalizedEmail = request.email().trim().toLowerCase();
        if (customerRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new DuplicateCustomerEmailException(normalizedEmail);
        }
        customer.update(request.name(), request.email(), request.phone(), request.status());
        return customerRepository.save(customer);
    }

    @Transactional
    public void delete(UUID id) {
        Customer customer = getById(id);
        customerRepository.delete(customer);
    }
}
