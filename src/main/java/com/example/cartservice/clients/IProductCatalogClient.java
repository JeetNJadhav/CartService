package com.example.cartservice.clients;

import com.example.cartservice.dtos.ProductDto;

import java.util.List;
import java.util.Map;

public interface IProductCatalogClient {
    Map<String, ProductDto> getProducts(List<String> productIds);
}
