package com.stockpilot.infrastructure.web;

import com.stockpilot.catalog.service.DuplicateSkuException;
import com.stockpilot.catalog.service.ProductNotFoundException;
import com.stockpilot.customer.service.CustomerNotFoundException;
import com.stockpilot.customer.service.DuplicateCustomerEmailException;
import com.stockpilot.inventory.service.InsufficientStockException;
import com.stockpilot.inventory.service.InventoryAlreadyInitializedException;
import com.stockpilot.inventory.service.InventoryNotInitializedException;
import com.stockpilot.inventory.service.InvalidReservationException;
import com.stockpilot.inventory.service.InventoryStockAlreadyExistsException;
import com.stockpilot.inventory.service.InventoryStockNotFoundException;
import com.stockpilot.order.service.CustomerNotActiveException;
import com.stockpilot.order.service.InvalidOrderException;
import com.stockpilot.order.service.InvalidOrderStateException;
import com.stockpilot.order.service.OrderNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ProductNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleProductNotFound(ProductNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(DuplicateSkuException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateSku(DuplicateSkuException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_SKU", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(CustomerNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleCustomerNotFound(CustomerNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(DuplicateCustomerEmailException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateCustomerEmail(DuplicateCustomerEmailException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_CUSTOMER_EMAIL", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InventoryNotInitializedException.class)
    public ResponseEntity<ApiErrorResponse> handleInventoryNotInitialized(InventoryNotInitializedException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "INVENTORY_NOT_INITIALIZED", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InventoryAlreadyInitializedException.class)
    public ResponseEntity<ApiErrorResponse> handleInventoryAlreadyInitialized(InventoryAlreadyInitializedException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVENTORY_ALREADY_INITIALIZED", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InventoryStockNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleStockNotFound(InventoryStockNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "INVENTORY_STOCK_NOT_FOUND", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InventoryStockAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponse> handleStockAlreadyExists(InventoryStockAlreadyExistsException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVENTORY_STOCK_ALREADY_EXISTS", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InsufficientStockException.class)
    public ResponseEntity<ApiErrorResponse> handleInsufficientStock(InsufficientStockException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InvalidReservationException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidReservation(InvalidReservationException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVALID_RESERVATION_STATE", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleOrderNotFound(OrderNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InvalidOrderException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOrder(InvalidOrderException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_ORDER", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(InvalidOrderStateException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOrderState(InvalidOrderStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "INVALID_ORDER_STATE", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(CustomerNotActiveException.class)
    public ResponseEntity<ApiErrorResponse> handleCustomerNotActive(CustomerNotActiveException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "CUSTOMER_NOT_ACTIVE", ex.getMessage(), request, List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiErrorResponse.FieldErrorDetail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toDetail)
                .toList();
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed", request, details);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<ApiErrorResponse.FieldErrorDetail> details = ex.getConstraintViolations().stream()
                .map(v -> new ApiErrorResponse.FieldErrorDetail(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed", request, details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed or invalid request", request, List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        String message = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : "";
        String lower = message == null ? "" : message.toLowerCase();
        if (lower.contains("uk_inventory_balance_product_id")) {
            return build(HttpStatus.CONFLICT, "INVENTORY_ALREADY_INITIALIZED", "Inventory already initialized for product", request, List.of());
        }
        if (lower.contains("uk_catalog_product_sku")) {
            return build(HttpStatus.CONFLICT, "DUPLICATE_SKU", "Product SKU already exists", request, List.of());
        }
        if (lower.contains("uk_orders_idempotency_key")) {
            return build(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
                    "Idempotency-Key is already being processed", request, List.of());
        }
        log.warn("Data integrity violation on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION", "Request conflicts with existing data", request, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected server error", request, List.of());
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String code, String message,
                                                   HttpServletRequest request,
                                                   List<ApiErrorResponse.FieldErrorDetail> details) {
        if (status.is4xxClientError()) {
            log.debug("api_error method={} path={} code={}", request.getMethod(), request.getRequestURI(), code);
        }
        ApiErrorResponse body = ApiErrorResponse.of(
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                request.getRequestURI(),
                details
        );
        return ResponseEntity.status(status).body(body);
    }

    private ApiErrorResponse.FieldErrorDetail toDetail(FieldError error) {
        return new ApiErrorResponse.FieldErrorDetail(error.getField(), error.getDefaultMessage());
    }
}
