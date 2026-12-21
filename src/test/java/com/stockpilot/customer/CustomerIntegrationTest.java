package com.stockpilot.customer;

import com.stockpilot.catalog.AbstractPostgresIntegrationTest;
import com.stockpilot.customer.web.CreateCustomerRequest;
import com.stockpilot.customer.web.CustomerResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void createGetUpdateAndDeleteCustomer() {
        CreateCustomerRequest request = new CreateCustomerRequest("Acme Corp", "buyer@acme.com", "+54 11 5555");

        ResponseEntity<CustomerResponse> create = restTemplate.postForEntity("/api/v1/customers", request, CustomerResponse.class);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(create.getBody()).isNotNull();
        assertThat(create.getBody().email()).isEqualTo("buyer@acme.com");

        UUID id = create.getBody().id();
        ResponseEntity<CustomerResponse> get = restTemplate.getForEntity("/api/v1/customers/{id}", CustomerResponse.class, id);
        assertThat(get.getStatusCode()).isEqualTo(HttpStatus.OK);

        Map<String, Object> update = Map.of("name", "Acme Inc", "email", "buyer@acme.com", "phone", "", "status", "INACTIVE");
        ResponseEntity<CustomerResponse> updated = restTemplate.exchange("/api/v1/customers/{id}", HttpMethod.PUT, new HttpEntity<>(update), CustomerResponse.class, id);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updated.getBody()).isNotNull();
        assertThat(updated.getBody().name()).isEqualTo("Acme Inc");

        ResponseEntity<Void> delete = restTemplate.exchange("/api/v1/customers/{id}", HttpMethod.DELETE, HttpEntity.EMPTY, Void.class, id);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    void duplicateEmailReturnsConflict() {
        CreateCustomerRequest request = new CreateCustomerRequest("Acme Corp", "dup@acme.com", null);
        assertThat(restTemplate.postForEntity("/api/v1/customers", request, CustomerResponse.class).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<Map> second = restTemplate.postForEntity("/api/v1/customers", request, Map.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody()).isNotNull();
        assertThat(second.getBody().get("code")).isEqualTo("DUPLICATE_CUSTOMER_EMAIL");
    }
}
