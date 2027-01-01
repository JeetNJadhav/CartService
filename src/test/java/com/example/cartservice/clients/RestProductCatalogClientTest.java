package com.example.cartservice.clients;

import com.example.cartservice.dtos.ProductDto;
import com.example.cartservice.exceptions.ProductCatalogUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class RestProductCatalogClientTest {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://catalog");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final RestProductCatalogClient client = new RestProductCatalogClient(builder.build());
    private final String id = UUID.randomUUID().toString();

    @Test
    void sendsOneBatchAndAcceptsOmittedProducts() {
        String missing = UUID.randomUUID().toString();
        String response = """
                [{"id":"%s","price":12.34,"name":"Bag","description":"Travel"}]
                """.formatted(id);
        server.expect(requestTo("http://catalog/products/by-ids"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string("[\"" + missing + "\",\"" + id + "\"]"))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        Map<String, ProductDto> result = client.getProducts(List.of(missing, id));
        assertEquals(1, result.size());
        assertEquals(new BigDecimal("12.34"), result.get(id).getPrice());
        server.verify();
    }

    @Test
    void rejectsInvalidResponsesInsteadOfTreatingThemAsMissingProducts() {
        String valid = "{\"id\":\"" + id + "\",\"price\":1}";
        for (String body : List.of("", "bad json", "[null]", "[{\"id\":\"other\",\"price\":2}]",
                "[{\"id\":\"" + id + "\"}]", "[" + valid + "," + valid + "]")) {
            server.reset();
            server.expect(anything()).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
            assertThrows(ProductCatalogUnavailableException.class, () -> client.getProducts(List.of(id)));
        }
    }

    @Test
    void mapsUpstreamFailuresToTemporaryUnavailability() {
        server.expect(anything()).andRespond(withServerError());
        assertThrows(ProductCatalogUnavailableException.class, () -> client.getProducts(List.of(id)));
    }
}
