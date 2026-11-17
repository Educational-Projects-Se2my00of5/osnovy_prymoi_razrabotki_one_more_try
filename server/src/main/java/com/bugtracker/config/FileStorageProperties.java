package com.bugtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки файлового хранилища вложений (локальная папка).
 */
@ConfigurationProperties(prefix = "app.file-storage")
public record FileStorageProperties(String dir) {
}
