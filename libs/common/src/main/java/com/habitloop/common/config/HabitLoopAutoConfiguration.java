package com.habitloop.common.config;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventBridgeProperties;
import com.habitloop.common.events.EventBridgePublisher;
import com.habitloop.common.security.HabitLoopSecurityProperties;
import com.habitloop.common.security.TenantContext;
import com.habitloop.common.web.CorrelationIdFilter;
import com.habitloop.common.web.GlobalExceptionHandler;
import com.habitloop.common.web.TenantMdcFilter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.core.Ordered;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;

@AutoConfiguration(before = {SecurityAutoConfiguration.class, OAuth2ResourceServerAutoConfiguration.class})
@EnableConfigurationProperties({EventBridgeProperties.class, HabitLoopSecurityProperties.class})
public class HabitLoopAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TenantContext tenantContext() {
        return new TenantContext();
    }

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    @Bean
    @ConditionalOnMissingBean
    public CorrelationIdFilter correlationIdFilter() {
        return new CorrelationIdFilter();
    }

    @Bean
    public FilterRegistrationBean<CorrelationIdFilter> correlationIdFilterRegistration(CorrelationIdFilter filter) {
        FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    @ConditionalOnMissingBean
    public TenantMdcFilter tenantMdcFilter() {
        return new TenantMdcFilter();
    }

    @Bean
    public FilterRegistrationBean<TenantMdcFilter> tenantMdcFilterRegistration(TenantMdcFilter filter) {
        FilterRegistrationBean<TenantMdcFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @ConditionalOnClass(JwtDecoder.class)
    @ConditionalOnMissingBean(JwtDecoder.class)
    public JwtDecoder jwtDecoder(@Value("${HABITLOOP_JWT_SECRET:}") String secret) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException("HABITLOOP_JWT_SECRET must contain at least 32 bytes for HS256.");
        }
        SecretKey key = new SecretKeySpec(secretBytes, "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain habitLoopSecurityFilterChain(
            HttpSecurity http,
            TenantMdcFilter tenantMdcFilter,
            HabitLoopSecurityProperties securityProperties) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                            .requestMatchers("/actuator/health", "/actuator/health/**").permitAll();
                    if (!securityProperties.getPublicPaths().isEmpty()) {
                        authorize.requestMatchers(securityProperties.getPublicPaths().toArray(String[]::new))
                                .permitAll();
                    }
                    authorize.anyRequest().authenticated();
                })
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(Customizer.withDefaults()))
                .addFilterAfter(tenantMdcFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @ConditionalOnMissingBean(EventBridgeClient.class)
    public EventBridgeClient eventBridgeClient(EventBridgeProperties properties) {
        var builder = EventBridgeClient.builder()
                .region(Region.of(System.getenv().getOrDefault("AWS_REGION", "us-east-1")));
        URI endpointOverride = properties.getEndpointOverride();
        if (endpointOverride != null) {
            builder.endpointOverride(endpointOverride);
        }
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean(DomainEventPublisher.class)
    public EventBridgePublisher domainEventPublisher(
            EventBridgeClient eventBridgeClient,
            ObjectMapper objectMapper,
            EventBridgeProperties properties) {
        return new EventBridgePublisher(eventBridgeClient, objectMapper, properties.getBusName());
    }
}
