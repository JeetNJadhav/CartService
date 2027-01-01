package com.example.cartservice.models;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class ProcessedRequest {
    private String requestId;
    private String productId;
    private int quantity;
    private Instant processedAt;
}
