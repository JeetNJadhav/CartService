package com.example.cartservice.services;

import com.example.cartservice.clients.IProductCatalogClient;
import com.example.cartservice.dtos.*;
import com.example.cartservice.exceptions.*;
import com.example.cartservice.models.*;
import com.example.cartservice.repositories.CartRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class CartService implements ICartService {
    private static final int MAX_PRODUCTS = 100;
    private static final int MAX_QUANTITY = 99;
    private static final int MAX_HISTORY = 100;
    private static final int MAX_ATTEMPTS = 3;

    private final CartRepository repository;
    private final IProductCatalogClient catalog;

    public CartService(CartRepository repository, IProductCatalogClient catalog) {
        this.repository = repository;
        this.catalog = catalog;
    }

    @Override
    public CartResponseDto review(UUID userId) {
        return describe(loadCart(userId), null);
    }

    @Override
    public CartResponseDto add(UUID userId, UUID productId, int quantity, UUID requestId) {
        validateQuantity(quantity);
        if (requestId == null) {
            throw new InvalidCartRequestException("Idempotency key is required.");
        }
        String key = requestId.toString();
        String id = productId.toString();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            Cart cart = loadCart(userId);
            if (alreadyAdded(cart, key, id, quantity)) {
                return describe(cart, null);
            }
            increaseQuantity(cart, productId, quantity);
            CartResponseDto response = describe(cart, id);
            remember(cart, key, id, quantity);
            try {
                Cart saved = save(cart);
                response.setVersion(publicVersion(saved));
                return response;
            } catch (OptimisticLockingFailureException | DuplicateKeyException conflict) {
                // Reload even after a concurrent first insert. The winner may have used our key.
            }
        }
        throw new CartConflictException("Cart changed concurrently. Retry with the same key.");
    }

    private boolean alreadyAdded(Cart cart, String key, String productId, int quantity) {
        List<ProcessedRequest> history = cart.getProcessedRequests();
        Instant cutoff = Instant.now().minus(Duration.ofHours(24));
        Iterator<ProcessedRequest> iterator = history.iterator();
        while (iterator.hasNext()) {
            ProcessedRequest entry = iterator.next();
            if (!entry.getProcessedAt().isAfter(cutoff)) {
                iterator.remove();
            } else if (key.equals(entry.getRequestId())) {
                if (!productId.equals(entry.getProductId()) || quantity != entry.getQuantity()) {
                    throw new CartConflictException("Idempotency key already used for another request.");
                }
                return true;
            }
        }
        return false;
    }

    private void remember(Cart cart, String key, String productId, int quantity) {
        ProcessedRequest entry = new ProcessedRequest();
        entry.setRequestId(key);
        entry.setProductId(productId);
        entry.setQuantity(quantity);
        entry.setProcessedAt(Instant.now());
        List<ProcessedRequest> history = cart.getProcessedRequests();
        if (history.size() >= MAX_HISTORY) {
            history.remove(0);
        }
        history.add(entry);
    }

    private void increaseQuantity(Cart cart, UUID productId, int quantity) {
        CartItem item = findItem(cart, productId);
        if (item == null) {
            if (cart.getItems().size() >= MAX_PRODUCTS) {
                throw new InvalidCartRequestException("A cart can contain at most 100 distinct products.");
            }
            item = new CartItem();
            item.setProductId(productId.toString());
            cart.getItems().add(item);
        }

        int combinedQuantity = item.getQuantity() + quantity;
        validateQuantity(combinedQuantity);
        item.setQuantity(combinedQuantity);
    }

    @Override
    public CartResponseDto update(UUID userId, UUID productId, int quantity, long version) {
        validateQuantity(quantity);
        Cart cart = loadCart(userId);
        checkVersion(cart, version);
        CartItem item = findItem(cart, productId);
        if (item == null) {
            throw new CartItemNotFoundException("Product is not in the cart.");
        }
        boolean changed = item.getQuantity() != quantity;
        item.setQuantity(quantity);
        CartResponseDto response = describe(cart, productId.toString());
        if (changed) {
            Cart saved = save(cart);
            response.setVersion(publicVersion(saved));
        }
        return response;
    }

    @Override
    public Optional<CartResponseDto> remove(UUID userId, UUID productId, long version) {
        Cart cart = loadCart(userId);
        CartItem item = findItem(cart, productId);
        if (item != null) {
            checkVersion(cart, version);
            cart.getItems().remove(item);
            cart = save(cart);
        }
        try {
            return Optional.of(describe(cart, null));
        } catch (ProductCatalogUnavailableException unavailable) {
            return Optional.empty();
        }
    }

    @Override
    public CartResponseDto clear(UUID userId, long version) {
        Cart cart = loadCart(userId);
        checkVersion(cart, version);
        if (!cart.getItems().isEmpty()) {
            cart.getItems().clear();
            cart = save(cart);
        }
        return describe(cart, null);
    }

    private Cart loadCart(UUID userId) {
        String owner = userId.toString();
        Optional<Cart> stored = repository.findById(owner);
        if (stored.isPresent()) {
            return stored.get();
        }

        Cart emptyCart = new Cart();
        emptyCart.setUserId(owner);
        return emptyCart;
    }

    private CartItem findItem(Cart cart, UUID productId) {
        String id = productId.toString();
        for (CartItem item : cart.getItems()) {
            if (id.equals(item.getProductId())) {
                return item;
            }
        }
        return null;
    }

    private void validateQuantity(int quantity) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new InvalidCartRequestException("Quantity must be between 1 and 99.");
        }
    }

    private Cart save(Cart cart) {
        cart.setUpdatedAt(Instant.now());
        return repository.save(cart);
    }

    // Reserve 0 for a missing document. The first MongoDB version is itself 0.
    private long publicVersion(Cart cart) {
        return cart.getVersion() == null ? 0 : cart.getVersion() + 1;
    }

    private void checkVersion(Cart cart, long expected) {
        if (publicVersion(cart) != expected) {
            throw new CartConflictException("Cart changed. Refresh it and retry.");
        }
    }

    private CartResponseDto describe(Cart cart, String requiredProductId) {
        CartResponseDto response = new CartResponseDto();
        response.setVersion(publicVersion(cart));
        if (cart.getItems().isEmpty()) {
            return response;
        }
        List<String> ids = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            ids.add(item.getProductId());
        }
        Map<String, ProductDto> products = catalog.getProducts(ids);
        if (requiredProductId != null && !products.containsKey(requiredProductId)) {
            throw new ProductNotFoundException("Product unavailable.");
        }
        for (CartItem item : cart.getItems()) {
            CartItemResponseDto line = new CartItemResponseDto();
            line.setProductId(item.getProductId());
            line.setQuantity(item.getQuantity());
            ProductDto product = products.get(item.getProductId());
            if (product != null) {
                fillProductDetails(line, product);
                response.setTotalAmount(response.getTotalAmount().add(line.getSubtotal()));
            }
            response.getItems().add(line);
            response.setTotalItems(response.getTotalItems() + item.getQuantity());
        }
        return response;
    }

    private void fillProductDetails(CartItemResponseDto line, ProductDto product) {
        line.setAvailable(true);
        line.setName(product.getName());
        line.setUnitPrice(product.getPrice());
        line.setSubtotal(product.getPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
        if (product.getImages() == null) {
            return;
        }
        for (ProductDto.Image image : product.getImages()) {
            if (image == null || image.getUrl() == null || image.getUrl().isBlank()) {
                continue;
            }
            if (image.isPrimary() || line.getImageUrl() == null) {
                line.setImageUrl(image.getUrl());
            }
        }
    }
}
