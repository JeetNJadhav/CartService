package com.example.cartservice.services;

import com.example.cartservice.exceptions.CartItemNotFoundException;
import com.example.cartservice.exceptions.InvalidCartRequestException;
import com.example.cartservice.models.Cart;
import com.example.cartservice.models.CartItem;
import com.example.cartservice.repositories.CartRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class CartService implements ICartService {
    private static final int MAX_PRODUCTS = 100;
    private static final int MAX_QUANTITY = 99;

    private final CartRepository repository;

    public CartService(CartRepository repository) {
        this.repository = repository;
    }

    @Override
    public Cart review(UUID userId) {
        return loadCart(userId);
    }

    @Override
    public Cart add(UUID userId, UUID productId, int quantity) {
        validateQuantity(quantity);
        Cart cart = loadCart(userId);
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
        return save(cart);
    }

    @Override
    public Cart update(UUID userId, UUID productId, int quantity) {
        validateQuantity(quantity);
        Cart cart = loadCart(userId);
        CartItem item = findItem(cart, productId);
        if (item == null) {
            throw new CartItemNotFoundException("Product is not in the cart.");
        }
        if (item.getQuantity() == quantity) {
            return cart;
        }

        item.setQuantity(quantity);
        return save(cart);
    }

    @Override
    public Cart remove(UUID userId, UUID productId) {
        Cart cart = loadCart(userId);
        CartItem item = findItem(cart, productId);
        if (item == null) {
            return cart;
        }

        cart.getItems().remove(item);
        return save(cart);
    }

    @Override
    public Cart clear(UUID userId) {
        Cart cart = loadCart(userId);
        if (cart.getItems().isEmpty()) {
            return cart;
        }

        // Keep the document so the version and processed request history survive.
        cart.getItems().clear();
        return save(cart);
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
}
