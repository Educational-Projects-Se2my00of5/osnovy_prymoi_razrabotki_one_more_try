package com.bugtracker.service;

import org.springframework.web.multipart.MultipartFile;

import java.io.UncheckedIOException;

/**
 * Файловое хранилище вложений (в СП-1 - «Файловое хранилище (S3)»).
 * S3-совместимая реализация появится позже; сейчас файлы хранятся локально.
 */
public interface FileStorage {

    /** Сохраняет файл и возвращает его публичный URL и имя на диске. */
    StoredFile store(MultipartFile file) throws UncheckedIOException;

    /** Результат сохранения файла. */
    record StoredFile(String url, String storedName) {
    }
}
