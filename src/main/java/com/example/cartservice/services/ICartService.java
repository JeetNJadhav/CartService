package com.example.cartservice.services;

import com.example.cartservice.dtos.CartResponseDto;

import java.util.Optional;
import java.util.UUID;

public interface ICartService {
    CartResponseDto review(UUID userId);

    CartResponseDto add(UUID userId, UUID productId, int quantity, UUID requestId);

    CartResponseDto update(UUID userId, UUID productId, int quantity, long version);

    Optional<CartResponseDto> remove(UUID userId, UUID productId, long version);

    CartResponseDto clear(UUID userId, long version);
}
