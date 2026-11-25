package com.habitloop.recommendation.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class DownstreamClientConfiguration {

    @Bean
    RestClient activityServiceRestClient(@Value("${habitloop.activity-service.url}") String serviceUrl) {
        return restClient(serviceUrl);
    }

    @Bean
    RestClient analyticsServiceRestClient(@Value("${habitloop.analytics-service.url}") String serviceUrl) {
        return restClient(serviceUrl);
    }

    private static RestClient restClient(String serviceUrl) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder()
                .baseUrl(serviceUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
