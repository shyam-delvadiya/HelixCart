package com.helixcart.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.security.Principal;

/**
 * Rate-limiter key resolution for Redis-backed {@code RequestRateLimiter}
 * filters (activated via the {@code ratelimit} profile).
 *
 * <p>Prefers the authenticated principal name so limits track individual users
 * across NAT/proxies, falling back to the client IP address for anonymous calls.
 */
@Configuration
public class RateLimitConfig {

    @Bean
    public KeyResolver clientKeyResolver() {
        return exchange -> exchange.getPrincipal()
                .map(Principal::getName)
                .filter(name -> !name.isBlank())
                .switchIfEmpty(Mono.fromSupplier(() -> {
                    InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
                    if (remote == null || remote.getAddress() == null) {
                        return "anonymous";
                    }
                    return remote.getAddress().getHostAddress();
                }));
    }
}
