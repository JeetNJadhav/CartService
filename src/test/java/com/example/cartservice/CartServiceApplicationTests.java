package com.example.cartservice;

import com.example.cartservice.controllers.CartController;
import com.example.cartservice.models.Cart;
import com.mongodb.client.MongoClient;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.mongodb.uri=mongodb://127.0.0.1/cart_mapping_test")
class CartServiceApplicationTests {
    @MockitoBean
    private MongoClient mongoClient;

    @Autowired
    private MongoConverter converter;

    @Test
    void keepsCartEndpointsUnregisteredUntilGatewayProtectionIsReady(@Autowired ApplicationContext context) {
        assertTrue(context.getBeansOfType(CartController.class).isEmpty());
    }

    @Test
    void newCartUsesTheOwnerAsItsDocumentId() {
        Cart cart = new Cart();
        cart.setUserId("550e8400-e29b-41d4-a716-446655440000");
        Document document = new Document();
        converter.write(cart, document);

        assertEquals(cart.getUserId(), document.getString("_id"));
        assertNull(cart.getVersion());
        assertTrue(document.getList("items", Document.class).isEmpty());
        assertTrue(document.getList("processedRequests", Document.class).isEmpty());
    }
}
