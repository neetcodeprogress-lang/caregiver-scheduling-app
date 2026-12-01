package com.caregiver.apigateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Sets the X-User-* headers the services rely on (id, email, title, phone) from the
 * Keycloak token. Runs on every route (see default-filters in application.properties).
 *
 * Any X-User-* header the client sent is removed first, so a caregiver can't send
 * "X-User-Title: MANAGER" and be treated as a manager. Only the gateway decides these.
 */
@Component
@Slf4j
public class UserHeaderFilter extends AbstractGatewayFilterFactory<Object> {

    static final String USER_HEADER_PREFIX = "X-User-";

    public UserHeaderFilter() {
        super(Object.class);
    }

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .map(principal -> withUserHeaders(exchange, ((JwtAuthenticationToken) principal).getToken()))
                .switchIfEmpty(Mono.fromSupplier(() -> withUserHeaders(exchange, null)))
                .flatMap(chain::filter);
    }

    /** Removes client-sent X-User-* headers, then sets them from the token (if there is one). */
    private ServerWebExchange withUserHeaders(ServerWebExchange exchange, Jwt jwt) {
        return exchange.mutate()
                .request(r -> r.headers(headers -> {
                    List<String> clientUserHeaders = headers.headerNames().stream()
                            .filter(name -> name.regionMatches(true, 0, USER_HEADER_PREFIX, 0, USER_HEADER_PREFIX.length()))
                            .toList();
                    clientUserHeaders.forEach(headers::remove);

                    if (jwt == null) {
                        return;
                    }
                    log.debug("Gateway Filter: setting user headers for User ID: {}", jwt.getSubject());
                    setIfPresent(headers, "X-User-Id", jwt.getSubject());
                    setIfPresent(headers, "X-User-Email", jwt.getClaimAsString("email"));
                    setIfPresent(headers, "X-User-Title", jwt.getClaimAsString("user-type"));
                    setIfPresent(headers, "X-User-Phone", jwt.getClaimAsString("phone-number"));
                }))
                .build();
    }

    private static void setIfPresent(HttpHeaders headers, String name, String value) {
        if (value != null) {
            headers.set(name, value);
        }
    }
}
