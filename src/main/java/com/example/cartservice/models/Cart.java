package com.example.cartservice.models;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Document(collection = "carts")
public class Cart {
    @Id
    private String userId;

    @Version
    private Long version;

    private List<CartItem> items = new ArrayList<>();
    private List<ProcessedRequest> processedRequests = new ArrayList<>();
    private Instant createdAt = Instant.now();
    private Instant updatedAt = createdAt;
}
