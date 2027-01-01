package com.example.cartservice.repositories;

import com.example.cartservice.models.Cart;
import com.example.cartservice.models.CartItem;
import com.example.cartservice.models.ProcessedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.mongodb.uri=${CART_TEST_MONGODB_URI}")
class CartRepositoryIT {
    @Autowired
    private CartRepository repository;

    @Test
    void storesItemsAndRequestHistoryInOneVersionedCart() {
        Cart cart = new Cart();
        String userId = UUID.randomUUID().toString();
        cart.setUserId(userId);

        CartItem item = new CartItem();
        item.setProductId(UUID.randomUUID().toString());
        item.setQuantity(2);
        cart.getItems().add(item);

        ProcessedRequest request = new ProcessedRequest();
        request.setRequestId(UUID.randomUUID().toString());
        request.setProductId(item.getProductId());
        request.setQuantity(2);
        request.setProcessedAt(Instant.now());
        cart.getProcessedRequests().add(request);

        repository.save(cart);
        try {
            Cart stored = repository.findById(userId).orElseThrow();
            assertEquals(0L, stored.getVersion());
            assertEquals(2, stored.getItems().get(0).getQuantity());
            assertEquals(item.getProductId(), stored.getItems().get(0).getProductId());
            assertEquals(request.getRequestId(), stored.getProcessedRequests().get(0).getRequestId());
            assertTrue(repository.findById(UUID.randomUUID().toString()).isEmpty());

            stored.getItems().get(0).setQuantity(3);
            repository.save(stored);
            assertEquals(1L, stored.getVersion());
            assertThrows(OptimisticLockingFailureException.class, () -> repository.save(cart));
            assertEquals(3, repository.findById(userId).orElseThrow().getItems().get(0).getQuantity());
        } finally {
            repository.deleteById(userId);
        }
    }
}
