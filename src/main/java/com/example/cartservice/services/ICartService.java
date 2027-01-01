package com.example.cartservice.services;

import com.example.cartservice.models.Cart;

import java.util.UUID;

public interface ICartService {
    Cart review(UUID userId);

    Cart add(UUID userId, UUID productId, int quantity);

    Cart update(UUID userId, UUID productId, int quantity);

    Cart remove(UUID userId, UUID productId);

    Cart clear(UUID userId);
}
