package com.example.cartservice.clients;

import com.example.cartservice.dtos.ProductDto;
import com.example.cartservice.exceptions.ProductCatalogUnavailableException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class RestProductCatalogClient implements IProductCatalogClient {
    private final RestClient client;

    public RestProductCatalogClient(RestClient client) {
        this.client = client;
    }

    @Override
    public Map<String, ProductDto> getProducts(List<String> productIds) {
        ProductDto[] products;
        try {
            products = client.post()
                    .uri("/products/by-ids")
                    .body(productIds)
                    .retrieve()
                    .body(ProductDto[].class);
        } catch (RestClientException error) {
            throw new ProductCatalogUnavailableException("Product lookup failed.");
        }
        if (products == null) {
            throw new ProductCatalogUnavailableException("Missing catalog response.");
        }

        // Batch results may arrive in any order and omit deleted products.
        Map<String, ProductDto> byId = new HashMap<>();
        for (ProductDto product : products) {
            if (product == null || product.getId() == null || !productIds.contains(product.getId())
                    || product.getPrice() == null || product.getPrice().signum() < 0
                    || byId.containsKey(product.getId())) {
                throw new ProductCatalogUnavailableException("Invalid catalog response.");
            }
            byId.put(product.getId(), product);
        }
        return byId;
    }
}
