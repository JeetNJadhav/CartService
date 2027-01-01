package com.example.cartservice.controllers;

import com.example.cartservice.dtos.*;
import com.example.cartservice.exceptions.InvalidCartRequestException;
import com.example.cartservice.services.ICartService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

// Deliberately unregistered until the gateway filter supplies verifiedUserId.
@RequestMapping("/cart")
public class CartController {
    private final ICartService service;

    public CartController(ICartService service) {
        this.service = service;
    }

    @GetMapping
    public CartResponseDto review(@RequestAttribute("verifiedUserId") UUID userId) {
        return service.review(userId);
    }

    @PostMapping("/items")
    public CartResponseDto add(@RequestAttribute("verifiedUserId") UUID userId,
                               @RequestHeader("Idempotency-Key") String key,
                               @Valid @RequestBody AddCartItemRequestDto request) {
        return service.add(userId, request.getProductId(), request.getQuantity(), canonicalId(key));
    }

    @PutMapping("/items/{productId}")
    public CartResponseDto update(@RequestAttribute("verifiedUserId") UUID userId,
                                  @PathVariable("productId") String productId,
                                  @Valid @RequestBody UpdateCartItemRequestDto request) {
        return service.update(userId, canonicalId(productId), request.getQuantity(), request.getVersion());
    }

    @DeleteMapping("/items/{productId}")
    public ResponseEntity<CartResponseDto> remove(@RequestAttribute("verifiedUserId") UUID userId,
            @PathVariable("productId") String productId, @RequestHeader("X-Cart-Version") long version) {
        validateVersion(version);
        Optional<CartResponseDto> response = service.remove(userId, canonicalId(productId), version);
        if (response.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(response.get());
    }

    @DeleteMapping
    public CartResponseDto clear(@RequestAttribute("verifiedUserId") UUID userId,
                                 @RequestHeader("X-Cart-Version") long version) {
        validateVersion(version);
        return service.clear(userId, version);
    }

    private void validateVersion(long version) {
        if (version < 0) {
            throw new InvalidCartRequestException("Version cannot be negative.");
        }
    }

    private UUID canonicalId(String value) {
        if (!value.matches("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) {
            throw new InvalidCartRequestException("Expected a UUID.");
        }
        return UUID.fromString(value);
    }
}
