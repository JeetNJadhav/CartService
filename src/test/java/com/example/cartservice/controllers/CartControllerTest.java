package com.example.cartservice.controllers;

import com.example.cartservice.dtos.CartResponseDto;
import com.example.cartservice.exceptions.CartConflictException;
import com.example.cartservice.exceptions.GlobalExceptionHandler;
import com.example.cartservice.exceptions.ProductCatalogUnavailableException;
import com.example.cartservice.exceptions.ProductNotFoundException;
import com.example.cartservice.services.ICartService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CartControllerTest {
    // Register only in standalone MVC tests, outside the application context.
    @RestController
    private class TestController extends CartController {
        TestController(ICartService service) {
            super(service);
        }
    }

    private final ICartService service = mock(ICartService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
    private final UUID owner = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private final UUID key = UUID.randomUUID();
    private final String body = "{\"productId\":\"" + product + "\",\"quantity\":2}";

    @Test
    void forwardsAddWithVerifiedOwnerAndRequestKey() throws Exception {
        when(service.add(owner, product, 2, key)).thenReturn(new CartResponseDto());
        mvc.perform(post("/cart/items").requestAttr("verifiedUserId", owner)
                .header("Idempotency-Key", key).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        verify(service).add(owner, product, 2, key);
    }

    @Test
    void rejectsInvalidInputsBeforeCallingService() throws Exception {
        mvc.perform(post("/cart/items").requestAttr("verifiedUserId", owner)
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        mvc.perform(post("/cart/items").requestAttr("verifiedUserId", owner)
                .header("Idempotency-Key", "1-1-1-1-1").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/cart/items/" + product).requestAttr("verifiedUserId", owner)
                .contentType(APPLICATION_JSON).content("{\"quantity\":0,\"version\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/cart").requestAttr("verifiedUserId", owner).header("X-Cart-Version", -1))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void translatesServiceErrorsAndSuccessfulUnpricedRemoval() throws Exception {
        when(service.review(owner)).thenThrow(new ProductCatalogUnavailableException("offline"));
        when(service.clear(owner, 1)).thenThrow(new CartConflictException("stale"));
        when(service.update(owner, product, 2, 1)).thenThrow(new ProductNotFoundException("missing"));
        when(service.remove(owner, product, 1)).thenReturn(Optional.empty());
        mvc.perform(get("/cart").requestAttr("verifiedUserId", owner))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(delete("/cart").requestAttr("verifiedUserId", owner).header("X-Cart-Version", 1))
                .andExpect(status().isConflict());
        mvc.perform(put("/cart/items/" + product).requestAttr("verifiedUserId", owner)
                .contentType(APPLICATION_JSON).content("{\"quantity\":2,\"version\":1}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/cart/items/" + product).requestAttr("verifiedUserId", owner)
                .header("X-Cart-Version", 1)).andExpect(status().isNoContent());
    }
}
