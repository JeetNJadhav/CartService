package com.example.cartservice.dtos;

import com.mongodb.client.MongoClient;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.mongodb.uri=mongodb://127.0.0.1/cart_mapping_test")
class CartDtoTest {
    @MockitoBean
    private MongoClient mongoClient;

    @Autowired
    private Validator validator;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void acceptsBothQuantityLimitsAndVersionZero() {
        AddCartItemRequestDto add = new AddCartItemRequestDto();
        add.setProductId(UUID.randomUUID());
        UpdateCartItemRequestDto update = new UpdateCartItemRequestDto();
        update.setVersion(0L);

        for (int quantity : new int[]{1, 99}) {
            add.setQuantity(quantity);
            update.setQuantity(quantity);
            assertTrue(validator.validate(add).isEmpty());
            assertTrue(validator.validate(update).isEmpty());
        }
    }

    @Test
    void requiresProductIdForAddition() {
        AddCartItemRequestDto add = new AddCartItemRequestDto();
        add.setQuantity(1);
        assertFalse(validator.validate(add).isEmpty());
    }

    @Test
    void rejectsMissingOrOutOfRangeQuantitiesOnBothRequests() {
        AddCartItemRequestDto add = new AddCartItemRequestDto();
        add.setProductId(UUID.randomUUID());
        UpdateCartItemRequestDto update = new UpdateCartItemRequestDto();
        update.setVersion(1L);

        for (Integer quantity : new Integer[]{null, -1, 0, 100}) {
            add.setQuantity(quantity);
            update.setQuantity(quantity);
            assertFalse(validator.validate(add).isEmpty());
            assertFalse(validator.validate(update).isEmpty());
        }
    }

    @Test
    void requiresNonNegativeVersionForUpdates() {
        UpdateCartItemRequestDto update = new UpdateCartItemRequestDto();
        update.setQuantity(1);
        assertFalse(validator.validate(update).isEmpty());
        update.setVersion(-1L);
        assertFalse(validator.validate(update).isEmpty());
    }

    @Test
    void rejectsMalformedProductId() {
        String json = """
                {"productId":"invalid","quantity":1}
                """;
        assertThrows(JacksonException.class, () -> mapper.readValue(json, AddCartItemRequestDto.class));
    }

    @Test
    void rejectsFractionalQuantitiesAndVersions() {
        String quantity = """
                {"quantity":1.5,"version":0}
                """;
        String version = """
                {"quantity":1,"version":2.5}
                """;
        assertThrows(JacksonException.class, () -> mapper.readValue(quantity, UpdateCartItemRequestDto.class));
        assertThrows(JacksonException.class, () -> mapper.readValue(version, UpdateCartItemRequestDto.class));
    }

    @Test
    void newCartHasEmptyItemsAndZeroTotals() {
        CartResponseDto cart = new CartResponseDto();
        assertTrue(cart.getItems().isEmpty());
        assertEquals(0, cart.getVersion());
        assertEquals(0, cart.getTotalItems());
        assertEquals(BigDecimal.ZERO, cart.getTotalAmount());
    }
}
