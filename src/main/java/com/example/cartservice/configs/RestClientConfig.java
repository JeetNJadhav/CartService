package com.example.cartservice.configs;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class RestClientConfig {
    @Bean
    public RestClient productCatalogRestClient(RestClient.Builder builder,
            @Value("${catalog.base-url}") String url,
            @Value("${catalog.connect-timeout}") Duration connect,
            @Value("${catalog.read-timeout}") Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connect);
        factory.setReadTimeout(read);
        return builder.baseUrl(url).requestFactory(factory).build();
    }
}
