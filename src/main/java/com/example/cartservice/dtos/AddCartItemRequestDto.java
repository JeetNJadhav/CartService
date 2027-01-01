package com.example.cartservice.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AddCartItemRequestDto {
    @NotNull
    private UUID productId;

    @NotNull
    @Min(1)
    @Max(99)
    private Integer quantity;
}
