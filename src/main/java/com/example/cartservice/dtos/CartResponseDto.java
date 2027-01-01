package com.example.cartservice.dtos;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class CartResponseDto {
    private long version;
    private List<CartItemResponseDto> items = new ArrayList<>();
    private int totalItems;
    private BigDecimal totalAmount = BigDecimal.ZERO;
}
