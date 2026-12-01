package com.caregiver.apigateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Unit tests for UserHeaderFilter: runs the filter on a fake request and checks which
 * X-User-* headers reach the next step (the "chain", which here just records the request).
 * No server, Keycloak or Eureka is started.
 */
class UserHeaderFilterTest {

    private final GatewayFilter filter = new UserHeaderFilter().apply(new Object());

    @Test
    void caregiverSendingManagerTitle_getsTitleFromToken() {
        // Arrange: a caregiver's token, but the client claims to be a manager
        MockServerWebExchange exchange = MockServerWebExchange.builder(
                        MockServerHttpRequest.get("/api/schedule/shift")
                                .header("X-User-Title", "MANAGER")
                                .header("X-User-Id", "someone-else"))
                .principal(tokenFor("kc-caregiver-1", "CAREGIVER"))
                .build();

        // Act
        HttpHeaders forwarded = runFilter(exchange);

        // Assert: the token wins, and the spoofed values are gone (not just added to)
        assertEquals("CAREGIVER", forwarded.getFirst("X-User-Title"));
        assertEquals(1, forwarded.get("X-User-Title").size());
        assertEquals("kc-caregiver-1", forwarded.getFirst("X-User-Id"));
        assertEquals(1, forwarded.get("X-User-Id").size());
    }

    @Test
    void setsAllUserHeadersFromToken() {
        // Arrange
        MockServerWebExchange exchange = MockServerWebExchange.builder(
                        MockServerHttpRequest.get("/api/user/profile"))
                .principal(tokenFor("kc-manager-1", "MANAGER"))
                .build();

        // Act
        HttpHeaders forwarded = runFilter(exchange);

        // Assert
        assertEquals("kc-manager-1", forwarded.getFirst("X-User-Id"));
        assertEquals("kc-manager-1@example.com", forwarded.getFirst("X-User-Email"));
        assertEquals("MANAGER", forwarded.getFirst("X-User-Title"));
        assertEquals("555-0100", forwarded.getFirst("X-User-Phone"));
    }

    @Test
    void clientUserHeaders_areRemovedInAnyCase_andOtherHeadersAreKept() {
        // Arrange: header names are case-insensitive, so "x-user-title" must be caught too.
        // "X-User-Nickname" isn't one the gateway sets, but the client still shouldn't control it.
        MockServerWebExchange exchange = MockServerWebExchange.builder(
                        MockServerHttpRequest.get("/api/carelog")
                                .header("x-user-title", "MANAGER")
                                .header("X-User-Nickname", "boss")
                                .header("Content-Type", "application/json"))
                .principal(tokenFor("kc-caregiver-1", "CAREGIVER"))
                .build();

        // Act
        HttpHeaders forwarded = runFilter(exchange);

        // Assert
        assertEquals("CAREGIVER", forwarded.getFirst("X-User-Title"));
        assertNull(forwarded.getFirst("X-User-Nickname"));
        assertEquals("application/json", forwarded.getFirst("Content-Type"));
    }

    @Test
    void noToken_clientUserHeadersAreStillRemoved() {
        // Arrange: no logged-in user (e.g. the public /eureka routes)
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/eureka/web")
                        .header("X-User-Title", "MANAGER"));

        // Act
        HttpHeaders forwarded = runFilter(exchange);

        // Assert
        assertFalse(forwarded.containsHeader("X-User-Title"));
    }

    @Test
    void missingClaim_headerIsLeftOut() {
        // Arrange: a token without a phone-number claim
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
                .subject("kc-caregiver-2").claim("user-type", "CAREGIVER").build();
        MockServerWebExchange exchange = MockServerWebExchange.builder(
                        MockServerHttpRequest.get("/api/user/profile")
                                .header("X-User-Phone", "555-9999"))
                .principal(new JwtAuthenticationToken(jwt))
                .build();

        // Act
        HttpHeaders forwarded = runFilter(exchange);

        // Assert: neither the client's value nor an empty header gets through
        assertFalse(forwarded.containsHeader("X-User-Phone"));
    }

    /** Runs the filter and returns the headers it passed on to the services. */
    private HttpHeaders runFilter(MockServerWebExchange exchange) {
        AtomicReference<HttpHeaders> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = e -> {
            forwarded.set(e.getRequest().getHeaders());
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return forwarded.get();
    }

    private static JwtAuthenticationToken tokenFor(String userId, String userType) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
                .subject(userId)
                .claim("email", userId + "@example.com")
                .claim("user-type", userType)
                .claim("phone-number", "555-0100")
                .build();
        return new JwtAuthenticationToken(jwt);
    }
}
