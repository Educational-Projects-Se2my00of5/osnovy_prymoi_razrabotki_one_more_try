package com.bugtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки JWT (HS256): секрет и срок жизни токена.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, int ttlMinutes) {
}
