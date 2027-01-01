package com.example.cartservice.services;

import com.example.cartservice.models.Cart;
import com.example.cartservice.repositories.CartRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.mongodb.uri=${CART_TEST_MONGODB_URI}")
class CartServiceIT {
    @Autowired
    private ICartService service;

    @Autowired
    private CartRepository repository;

    @Test
    void storesChangesSeparatelyForEachOwner() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID product = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        try {
            service.add(first, product, 2);
            service.add(first, product, 3);
            service.add(second, product, 1);
            assertEquals(5, service.review(first).getItems().get(0).getQuantity());

            service.update(first, product, 4);
            service.add(first, other, 2);
            service.remove(first, other);
            Cart remaining = service.review(first);
            assertEquals(1, remaining.getItems().size());
            assertEquals(4, remaining.getItems().get(0).getQuantity());

            service.clear(first);
            Cart cleared = repository.findById(first.toString()).orElseThrow();
            assertTrue(cleared.getItems().isEmpty());
            assertTrue(cleared.getVersion() > remaining.getVersion());
            assertEquals(1, service.review(second).getItems().get(0).getQuantity());
        } finally {
            repository.deleteById(first.toString());
            repository.deleteById(second.toString());
        }
    }
}
