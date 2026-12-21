package com.stockpilot.customer.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.customer.service.CustomerService;
import com.stockpilot.customer.service.DuplicateCustomerEmailException;
import com.stockpilot.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
@Import(GlobalExceptionHandler.class)
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CustomerService customerService;

    @Test
    void createReturnsCreatedCustomer() throws Exception {
        UUID id = UUID.randomUUID();
        Customer customer = new Customer(id, "John Doe", "john.doe@example.com", null, CustomerStatus.ACTIVE, Instant.now(), Instant.now());
        when(customerService.create(any(CreateCustomerRequest.class))).thenReturn(customer);

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCustomerRequest("John Doe", "john.doe@example.com", null))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/customers/" + id))
                .andExpect(jsonPath("$.email").value("john.doe@example.com"));
    }

    @Test
    void createReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void getReturnsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(customerService.getById(id)).thenThrow(new CustomerNotFoundException(id.toString()));

        mockMvc.perform(get("/api/v1/customers/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
    }

    @Test
    void createReturnsConflictOnDuplicateEmail() throws Exception {
        when(customerService.create(any(CreateCustomerRequest.class))).thenThrow(new DuplicateCustomerEmailException("john.doe@example.com"));

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCustomerRequest("John Doe", "john.doe@example.com", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CUSTOMER_EMAIL"));
    }

    @Test
    void listReturnsPagedCustomers() throws Exception {
        Customer customer = new Customer(UUID.randomUUID(), "John Doe", "john.doe@example.com", null, CustomerStatus.ACTIVE, Instant.now(), Instant.now());
        when(customerService.list(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(customer)));

        mockMvc.perform(get("/api/v1/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("john.doe@example.com"))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }
}
