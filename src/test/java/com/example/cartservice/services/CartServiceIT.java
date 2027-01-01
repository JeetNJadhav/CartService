package com.example.cartservice.services;

import com.example.cartservice.dtos.CartResponseDto;
import com.example.cartservice.exceptions.CartConflictException;
import com.example.cartservice.models.Cart;
import com.example.cartservice.repositories.CartRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.mongodb.uri=${CART_TEST_MONGODB_URI}")
class CartServiceIT {
    @Autowired
    private ICartService service;

    @Autowired
    private CartRepository repository;

    @Value("${CART_TEST_PRODUCT_ID}")
    private UUID product;

    @Value("${CART_TEST_OTHER_ID}")
    private UUID other;

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @AfterEach
    void cleanUp() {
        repository.deleteById(first.toString());
        repository.deleteById(second.toString());
    }

    @Test
    void pricesChangesSeparatelyForEachOwnerAndRemembersKeysAfterClear() {
        UUID key = UUID.randomUUID();
        CartResponseDto initial = service.add(first, product, 2, key);
        assertEquals(1, initial.getVersion());
        assertThrows(CartConflictException.class, () -> service.clear(first, 0));
        service.add(first, product, 3, UUID.randomUUID());
        service.add(second, product, 1, key);
        CartResponseDto current = service.review(first);
        assertEquals(5, current.getTotalItems());
        BigDecimal price = current.getItems().get(0).getUnitPrice();
        assertEquals(price.multiply(BigDecimal.valueOf(5)), current.getTotalAmount());

        service.update(first, product, 4, current.getVersion());
        CartResponseDto both = service.add(first, other, 2, UUID.randomUUID());
        assertEquals(2, both.getItems().size());
        CartResponseDto remaining = service.remove(first, other, both.getVersion()).orElseThrow();
        assertEquals(4, remaining.getTotalItems());

        CartResponseDto cleared = service.clear(first, remaining.getVersion());
        assertTrue(cleared.getVersion() > remaining.getVersion());
        assertTrue(service.add(first, product, 2, key).getItems().isEmpty());
        Cart stored = repository.findById(first.toString()).orElseThrow();
        assertTrue(stored.getItems().isEmpty());
        assertEquals(1, service.review(second).getTotalItems());
    }

    @Test
    void concurrentAddsCountEachDistinctKeyOnce() throws Exception {
        UUID sameKey = UUID.randomUUID();
        addTogether(sameKey, sameKey);
        assertEquals(1, service.review(first).getTotalItems());
        addTogether(UUID.randomUUID(), UUID.randomUUID());
        assertEquals(3, service.review(first).getTotalItems());
    }

    private void addTogether(UUID left, UUID right) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<CartResponseDto> firstAdd = submitAdd(workers, start, left);
            Future<CartResponseDto> secondAdd = submitAdd(workers, start, right);
            start.countDown();
            firstAdd.get(30, TimeUnit.SECONDS);
            secondAdd.get(30, TimeUnit.SECONDS);
        } finally {
            workers.shutdownNow();
            workers.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private Future<CartResponseDto> submitAdd(ExecutorService workers, CountDownLatch start, UUID key) {
        return workers.submit(() -> {
            start.await();
            return service.add(first, product, 1, key);
        });
    }
}
