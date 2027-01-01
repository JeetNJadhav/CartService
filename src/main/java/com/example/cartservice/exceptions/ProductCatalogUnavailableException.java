package com.example.cartservice.exceptions;

public class ProductCatalogUnavailableException extends RuntimeException {
    public ProductCatalogUnavailableException(String message) {
        super(message);
    }
}
