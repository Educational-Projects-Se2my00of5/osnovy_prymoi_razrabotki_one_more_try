package com.bugtracker.api;

import com.bugtracker.api.error.BusinessException;
import com.bugtracker.service.LocalFileStorage;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Отдача сохранённых файлов: fileUrl вложений указывает на /api/files/{имя}.
 */
@RestController
public class FileController {

    private final LocalFileStorage fileStorage;

    public FileController(LocalFileStorage fileStorage) {
        this.fileStorage = fileStorage;
    }

    @GetMapping("/files/{name:.+}")
    public ResponseEntity<Resource> get(@PathVariable String name) throws MalformedURLException {
        if (name.contains("..") || name.contains("/") || name.contains("\\")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Некорректное имя файла");
        }
        Path path = fileStorage.resolveStored(name);
        if (!Files.exists(path)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Файл не найден");
        }
        Resource resource = new UrlResource(path.toUri());
        MediaType mediaType = MediaTypeFactory.getMediaType(resource.getFilename())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(mediaType).body(resource);
    }
}
