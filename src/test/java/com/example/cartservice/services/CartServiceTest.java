package com.example.cartservice.services;

import com.example.cartservice.clients.IProductCatalogClient;
import com.example.cartservice.dtos.CartResponseDto;
import com.example.cartservice.dtos.ProductDto;
import com.example.cartservice.exceptions.*;
import com.example.cartservice.models.Cart;
import com.example.cartservice.models.CartItem;
import com.example.cartservice.models.ProcessedRequest;
import com.example.cartservice.repositories.CartRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {
    @Mock
    private CartRepository repository;

    @Mock
    private IProductCatalogClient catalog;

    private final UUID key = UUID.randomUUID();
    private CartService service;
    private final UUID owner = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CartService(repository, catalog);
    }

    @Test
    void reviewingAnUnknownCartDoesNotCreateADocument() {
        CartResponseDto cart = service.review(owner);

        assertEquals(0, cart.getVersion());
        verifyNoInteractions(catalog);
        assertTrue(cart.getItems().isEmpty());
        verify(repository).findById(owner.toString());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void firstAdditionSavesOneItemForTheOwner() {
        when(repository.save(any(Cart.class))).thenAnswer(call -> call.getArgument(0));

        provideProduct();
        CartResponseDto saved = service.add(owner, product, 1, key);

        assertEquals(1, saved.getItems().size());
        assertEquals(product.toString(), saved.getItems().get(0).getProductId());
        assertEquals(1, saved.getItems().get(0).getQuantity());
        verify(repository).save(argThat(cart -> owner.toString().equals(cart.getUserId())));
    }

    @Test
    void fullCartAllowsMoreOfAnExistingProduct() {
        Cart cart = existingCart(98, 100);
        when(repository.save(cart)).thenReturn(cart);

        provideProduct();
        CartResponseDto saved = service.add(owner, product, 1, key);

        assertEquals(100, saved.getItems().size());
        assertEquals(99, saved.getItems().get(0).getQuantity());
    }

    @Test
    void rejectsThe101stDistinctProduct() {
        Cart cart = existingCart(1, 100);

        assertThrows(InvalidCartRequestException.class, () -> service.add(owner, UUID.randomUUID(), 1, key));
        assertEquals(100, cart.getItems().size());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsExcessCombinedQuantityWithoutChangingTheItem() {
        Cart cart = existingCart(98, 1);

        assertThrows(InvalidCartRequestException.class, () -> service.add(owner, product, 2, key));
        assertEquals(98, cart.getItems().get(0).getQuantity());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsInvalidQuantityBeforeDatabaseAccess() {
        for (int quantity : new int[]{-1, 0, 100, Integer.MAX_VALUE}) {
            assertThrows(InvalidCartRequestException.class, () -> service.add(owner, product, quantity, key));
            assertThrows(InvalidCartRequestException.class, () -> service.update(owner, product, quantity, 0));
        }
        verifyNoInteractions(repository);
    }

    @Test
    void updateReplacesQuantityAndRefreshesTimestamp() {
        Cart cart = existingCart(7, 1);
        cart.setUpdatedAt(Instant.EPOCH);
        when(repository.save(cart)).thenReturn(cart);

        provideProduct();
        CartResponseDto saved = service.update(owner, product, 2, 1);

        assertEquals(2, saved.getItems().get(0).getQuantity());
        assertTrue(cart.getUpdatedAt().isAfter(Instant.EPOCH));
    }

    @Test
    void updateRequiresAnExistingItem() {
        assertThrows(CartItemNotFoundException.class, () -> service.update(owner, product, 3, 0));
        verify(repository, never()).save(any());
    }

    @Test
    void removingTwiceOnlyWritesOnceAndKeepsOtherItems() {
        Cart cart = existingCart(3, 2);
        CartItem other = cart.getItems().get(1);
        when(repository.save(cart)).thenReturn(cart);

        service.remove(owner, product, 1);
        service.remove(owner, product, 1);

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

        service.clear(owner, 1);
        service.clear(owner, 1);

        assertTrue(cart.getItems().isEmpty());
        assertSame(history, cart.getProcessedRequests().get(0));
        verify(repository).save(cart);
    }

    @Test
    void reviewKeepsUnavailableLinesButExcludesTheirCost() {
        Cart cart = existingCart(3, 2);
        provideProduct();
        CartResponseDto result = service.review(owner);
        assertEquals(new BigDecimal("13.05"), result.getTotalAmount());
        assertEquals(6, result.getTotalItems());
        assertEquals("primary", result.getItems().get(0).getImageUrl());
        assertFalse(result.getItems().get(1).isAvailable());
        assertNull(result.getItems().get(1).getSubtotal());
        verify(catalog).getProducts(List.of(product.toString(), cart.getItems().get(1).getProductId()));
    }

    @Test
    void unavailableProductAndOutagePreventWrites() {
        assertThrows(ProductNotFoundException.class, () -> service.add(owner, product, 1, key));
        existingCart(1, 1);
        when(catalog.getProducts(anyList())).thenThrow(new ProductCatalogUnavailableException("offline"));
        assertThrows(ProductCatalogUnavailableException.class, () -> service.update(owner, product, 2, 1));
        verify(repository, never()).save(any());
    }

    @Test
    void removalSurvivesPricingOutage() {
        Cart cart = existingCart(1, 2);
        when(repository.save(cart)).thenReturn(cart);
        when(catalog.getProducts(anyList())).thenThrow(new ProductCatalogUnavailableException("offline"));
        assertTrue(service.remove(owner, product, 1).isEmpty());
        verify(repository).save(cart);
        assertEquals(1, cart.getItems().size());
    }

    @Test
    void staleVersionPreventsAllAbsoluteWrites() {
        existingCart(1, 1);
        assertThrows(CartConflictException.class, () -> service.update(owner, product, 3, 0));
        assertThrows(CartConflictException.class, () -> service.remove(owner, product, 0));
        assertThrows(CartConflictException.class, () -> service.clear(owner, 0));
        verify(repository, never()).save(any());
        verifyNoInteractions(catalog);
    }

    @Test
    void replayReturnsCurrentCartAndRejectsChangedPayload() {
        Cart cart = existingCart(1, 1);
        when(repository.save(cart)).thenReturn(cart);
        provideProduct();
        service.add(owner, product, 2, key);
        assertEquals(3, service.add(owner, product, 2, key).getTotalItems());
        assertThrows(CartConflictException.class, () -> service.add(owner, product, 3, key));
        assertThrows(CartConflictException.class, () -> service.add(owner, UUID.randomUUID(), 2, key));
        verify(repository).save(cart);
    }

    @Test
    void expiresOldKeysAndKeepsLatestHundred() {
        Cart cart = existingCart(1, 1);
        when(repository.save(cart)).thenReturn(cart);
        provideProduct();
        for (int index = 0; index <= 100; index++) {
            ProcessedRequest entry = new ProcessedRequest();
            entry.setRequestId(index == 0 ? key.toString() : UUID.randomUUID().toString());
            entry.setProcessedAt(index == 0 ? Instant.EPOCH : Instant.now());
            cart.getProcessedRequests().add(entry);
        }
        ProcessedRequest oldest = cart.getProcessedRequests().get(1);
        service.add(owner, product, 1, key);
        assertEquals(100, cart.getProcessedRequests().size());
        assertFalse(cart.getProcessedRequests().contains(oldest));
        assertEquals(key.toString(), cart.getProcessedRequests().get(99).getRequestId());
    }

    @Test
    void stopsAfterThreeConflicts() {
        provideProduct();
        when(repository.save(any(Cart.class))).thenThrow(new DuplicateKeyException("insert"))
                .thenThrow(new OptimisticLockingFailureException("write"));
        assertThrows(CartConflictException.class, () -> service.add(owner, product, 1, key));
        verify(repository, times(3)).findById(owner.toString());
        verify(repository, times(3)).save(any());
    }

    private void provideProduct() {
        ProductDto item = new ProductDto();
        item.setId(product.toString());
        item.setPrice(new BigDecimal("4.35"));
        ProductDto.Image fallback = new ProductDto.Image();
        fallback.setUrl("fallback");
        ProductDto.Image primary = new ProductDto.Image();
        primary.setPrimary(true);
        primary.setUrl("primary");
        item.setImages(List.of(fallback, primary));
        when(catalog.getProducts(anyList())).thenReturn(Map.of(item.getId(), item));
    }

    private Cart existingCart(int quantity, int distinctProducts) {
        Cart cart = new Cart();
        cart.setUserId(owner.toString());
        cart.setVersion(0L);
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
