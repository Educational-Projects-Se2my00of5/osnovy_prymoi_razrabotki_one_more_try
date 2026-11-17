package com.bugtracker.api.error;

import org.springframework.http.HttpStatus;

/**
 * Бизнес-ошибка с HTTP-статусом и сообщением для ProblemDetail.
 * Тексты сообщений берутся из сценариев (docs/diagrams/05_процессы.md).
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
