package com.caregiver.apigateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

//header filter, to solve / help keycloak mapping to user service
@Component
@Slf4j
public class UserHeaderFilter extends AbstractGatewayFilterFactory<Object> {

    public UserHeaderFilter() {
        super(Object.class);
    }

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> exchange.getPrincipal()
                .filter(principal -> principal instanceof JwtAuthenticationToken)
                .cast(JwtAuthenticationToken.class)
                .map(jwtToken -> {
                    Jwt jwt = jwtToken.getToken();
                    String userId = jwt.getSubject();

                    log.info("Gateway Filter: Extracting headers for User ID: {}", userId);

                    // Mutate the request to add headers
                    return exchange.mutate()
                            .request(r -> r
                                    .header("X-User-Id", userId)
                                    .header("X-User-Email", jwt.getClaimAsString("email"))
                                    .header("X-User-Title", jwt.getClaimAsString("user-type"))
                                    .header("X-User-Phone", jwt.getClaimAsString("phone-number"))
                            ).build();
                })
                .defaultIfEmpty(exchange)
                .flatMap(chain::filter);
    }
}