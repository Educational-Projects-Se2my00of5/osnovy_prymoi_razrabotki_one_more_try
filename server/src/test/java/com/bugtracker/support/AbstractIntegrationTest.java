package com.bugtracker.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * База интеграционных тестов промта 08: PostgreSQL 16 в Testcontainers.
 * Диалект PostgreSQL обязателен (Flyway-миграции и SQL проекта), поэтому H2
 * не используется. Контейнер поднимается один раз на JVM (singleton pattern)
 * и переиспользуется всеми тестовыми классами; Ryuk удаляет его после прогона.
 * Каждый тест выполняется в транзакции и откатывает созданные данные.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public abstract class AbstractIntegrationTest {

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:16-alpine")
                    .withDatabaseName("bugtracker")
                    .withUsername("bugtracker")
                    .withPassword("bugtracker_test");

    /** Временный каталог вложений, чтобы тесты не писали в ./data/files. */
    private static final Path FILE_STORAGE_DIR;

    static {
        POSTGRES.start();
        try {
            FILE_STORAGE_DIR = Files.createTempDirectory("bugtracker-test-files-");
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось создать временный каталог для вложений", e);
        }
    }

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.file-storage.dir", () -> FILE_STORAGE_DIR.toString());
    }
}
