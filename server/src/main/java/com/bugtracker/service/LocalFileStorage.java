package com.bugtracker.service;

import com.bugtracker.config.FileStorageProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Локальная реализация FileStorage: файлы кладутся в настроенную папку,
 * имя на диске - UUID с расширением оригинала, наружу отдаётся URL /api/files/{name}.
 */
@Component
public class LocalFileStorage implements FileStorage {

    private final Path baseDir;

    public LocalFileStorage(FileStorageProperties properties) {
        this.baseDir = Path.of(properties.dir()).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile store(MultipartFile file) {
        String extension = extractExtension(file.getOriginalFilename());
        String storedName = UUID.randomUUID() + (extension.isEmpty() ? "" : "." + extension);
        try {
            Files.createDirectories(baseDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, baseDir.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить файл", e);
        }
        return new StoredFile("/api/files/" + storedName, storedName);
    }

    /** Путь сохранённого файла по его имени на диске (для отдачи клиенту). */
    public Path resolveStored(String storedName) {
        return baseDir.resolve(storedName).normalize();
    }

    /** Расширение оригинала: только латиница/цифры, не длиннее 10 символов. */
    private String extractExtension(String originalName) {
        if (originalName == null) {
            return "";
        }
        int dot = originalName.lastIndexOf('.');
        if (dot < 0 || dot == originalName.length() - 1) {
            return "";
        }
        String ext = originalName.substring(dot + 1).toLowerCase();
        return ext.matches("[a-z0-9]{1,10}") ? ext : "";
    }
}
