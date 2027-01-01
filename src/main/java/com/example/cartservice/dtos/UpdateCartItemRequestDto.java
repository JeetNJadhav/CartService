package com.example.cartservice.dtos;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateCartItemRequestDto {
    @NotNull
    @Min(1)
    @Max(99)
    private Integer quantity;

    @NotNull
    @PositiveOrZero
    private Long version;
}
