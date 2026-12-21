package com.stockpilot.customer.service;

import com.stockpilot.customer.domain.Customer;
import com.stockpilot.customer.domain.CustomerStatus;
import com.stockpilot.customer.repository.CustomerRepository;
import com.stockpilot.customer.web.CreateCustomerRequest;
import com.stockpilot.customer.web.UpdateCustomerRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    private CustomerService service;

    @BeforeEach
    void setUp() {
        service = new CustomerService(customerRepository);
    }

    @Test
    void createNormalizesEmailAndName() {
        when(customerRepository.existsByEmailIgnoreCase("john.doe@example.com")).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        Customer result = service.create(new CreateCustomerRequest("  John Doe  ", "  John.Doe@Example.com  ", "  +1 555  "));

        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("John Doe");
        assertThat(captor.getValue().getEmail()).isEqualTo("john.doe@example.com");
        assertThat(captor.getValue().getPhone()).isEqualTo("+1 555");
        assertThat(result.getStatus()).isEqualTo(CustomerStatus.ACTIVE);
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(customerRepository.existsByEmailIgnoreCase("john.doe@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateCustomerRequest("John", "john.doe@example.com", null)))
                .isInstanceOf(DuplicateCustomerEmailException.class);

        verify(customerRepository, never()).save(any());
    }

    @Test
    void updateRejectsEmailUsedByAnotherCustomer() {
        UUID id = UUID.randomUUID();
        Customer existing = new Customer(id, "Jane", "jane@example.com", null, CustomerStatus.ACTIVE, Instant.now(), Instant.now());
        when(customerRepository.findById(id)).thenReturn(Optional.of(existing));
        when(customerRepository.existsByEmailIgnoreCaseAndIdNot("john.doe@example.com", id)).thenReturn(true);

        assertThatThrownBy(() -> service.update(id, new UpdateCustomerRequest("Jane", "john.doe@example.com", null, CustomerStatus.ACTIVE)))
                .isInstanceOf(DuplicateCustomerEmailException.class);
    }

    @Test
    void getByIdThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(customerRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(id))
                .isInstanceOf(CustomerNotFoundException.class)
                .hasMessageContaining(id.toString());
    }
}
