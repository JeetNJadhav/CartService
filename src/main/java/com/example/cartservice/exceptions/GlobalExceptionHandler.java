package com.example.cartservice.exceptions;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Map<String, String>> invalidInput() {
        return error(400, "Check request fields, headers, UUIDs and quantity (1 to 99).");
    }

    @ExceptionHandler(InvalidCartRequestException.class)
    public ResponseEntity<Map<String, String>> invalidCart(InvalidCartRequestException error) {
        return error(400, error.getMessage());
    }

    @ExceptionHandler({ProductNotFoundException.class, CartItemNotFoundException.class})
    public ResponseEntity<Map<String, String>> missing(RuntimeException error) {
        return error(404, error.getMessage());
    }

    @ExceptionHandler(CartConflictException.class)
    public ResponseEntity<Map<String, String>> conflict(CartConflictException error) {
        return error(409, error.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, String>> stale() {
        return error(409, "Cart changed. Refresh and retry.");
    }

    @ExceptionHandler({DataAccessException.class, ProductCatalogUnavailableException.class})
    public ResponseEntity<Map<String, String>> unavailable() {
        return error(503, "Cart storage or product catalog temporarily unavailable.");
    }

    private ResponseEntity<Map<String, String>> error(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
