package com.example.cartservice.services;

import com.example.cartservice.exceptions.CartItemNotFoundException;
import com.example.cartservice.exceptions.InvalidCartRequestException;
import com.example.cartservice.models.Cart;
import com.example.cartservice.models.CartItem;
import com.example.cartservice.models.ProcessedRequest;
import com.example.cartservice.repositories.CartRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {
    @Mock
    private CartRepository repository;

    private CartService service;
    private final UUID owner = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CartService(repository);
    }

    @Test
    void reviewingAnUnknownCartDoesNotCreateADocument() {
        Cart cart = service.review(owner);

        assertEquals(owner.toString(), cart.getUserId());
        assertTrue(cart.getItems().isEmpty());
        verify(repository).findById(owner.toString());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void firstAdditionSavesOneItemForTheOwner() {
        when(repository.save(any(Cart.class))).thenAnswer(call -> call.getArgument(0));

        Cart saved = service.add(owner, product, 1);

        assertEquals(owner.toString(), saved.getUserId());
        assertEquals(1, saved.getItems().size());
        assertEquals(product.toString(), saved.getItems().get(0).getProductId());
        assertEquals(1, saved.getItems().get(0).getQuantity());
        verify(repository).save(saved);
    }

    @Test
    void fullCartAllowsMoreOfAnExistingProduct() {
        Cart cart = existingCart(98, 100);
        when(repository.save(cart)).thenReturn(cart);

        Cart saved = service.add(owner, product, 1);

        assertEquals(100, saved.getItems().size());
        assertEquals(99, saved.getItems().get(0).getQuantity());
    }

    @Test
    void rejectsThe101stDistinctProduct() {
        Cart cart = existingCart(1, 100);

        assertThrows(InvalidCartRequestException.class, () -> service.add(owner, UUID.randomUUID(), 1));
        assertEquals(100, cart.getItems().size());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsExcessCombinedQuantityWithoutChangingTheItem() {
        Cart cart = existingCart(98, 1);

        assertThrows(InvalidCartRequestException.class, () -> service.add(owner, product, 2));
        assertEquals(98, cart.getItems().get(0).getQuantity());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsInvalidQuantityBeforeDatabaseAccess() {
        for (int quantity : new int[]{-1, 0, 100, Integer.MAX_VALUE}) {
            assertThrows(InvalidCartRequestException.class, () -> service.add(owner, product, quantity));
            assertThrows(InvalidCartRequestException.class, () -> service.update(owner, product, quantity));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void updateReplacesQuantityAndRefreshesTimestamp() {
        Cart cart = existingCart(7, 1);
        cart.setUpdatedAt(Instant.EPOCH);
        when(repository.save(cart)).thenReturn(cart);

        Cart saved = service.update(owner, product, 2);

        assertEquals(2, saved.getItems().get(0).getQuantity());
        assertTrue(saved.getUpdatedAt().isAfter(Instant.EPOCH));
    }

    @Test
    void updateRequiresAnExistingItem() {
        assertThrows(CartItemNotFoundException.class, () -> service.update(owner, product, 3));
        verify(repository, never()).save(any());
    }

    @Test
    void removingTwiceOnlyWritesOnceAndKeepsOtherItems() {
        Cart cart = existingCart(3, 2);
        CartItem other = cart.getItems().get(1);
        when(repository.save(cart)).thenReturn(cart);

        service.remove(owner, product);
        service.remove(owner, product);

        assertEquals(1, cart.getItems().size());
        assertSame(other, cart.getItems().get(0));
        verify(repository).save(cart);
    }

    @Test
    void clearPreservesHistoryAndSkipsEmptyWrites() {
        Cart cart = existingCart(3, 2);
        ProcessedRequest history = new ProcessedRequest();
        cart.getProcessedRequests().add(history);
        when(repository.save(cart)).thenReturn(cart);

        service.clear(owner);
        service.clear(owner);

        assertTrue(cart.getItems().isEmpty());
        assertSame(history, cart.getProcessedRequests().get(0));
        verify(repository).save(cart);
    }

    private Cart existingCart(int quantity, int distinctProducts) {
        Cart cart = new Cart();
        cart.setUserId(owner.toString());
        for (int index = 0; index < distinctProducts; index++) {
            CartItem item = new CartItem();
            UUID id = index == 0 ? product : UUID.randomUUID();
            item.setProductId(id.toString());
            item.setQuantity(quantity);
            cart.getItems().add(item);
        }
        when(repository.findById(owner.toString())).thenReturn(Optional.of(cart));
        return cart;
    }
}
