package com.example.cartservice.dtos;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
public class ProductDto {
    private String id;
    private String name;
    private BigDecimal price;
    private List<Image> images;

    @Getter
    @Setter
    public static class Image {
        private String url;
        private boolean primary;
    }
}
