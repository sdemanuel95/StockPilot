package com.stockpilot.customer.service;

public class DuplicateCustomerEmailException extends RuntimeException {

    private final String email;

    public DuplicateCustomerEmailException(String email) {
        super("Customer email already exists: " + email);
        this.email = email;
    }

    public String getEmail() {
        return email;
    }
}
