package com.bugtracker.api.error;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Центральная обработка ошибок в формате RFC 7807 (ProblemDetail).
 * Тексты для валидации и бизнес-правил взяты из сценариев (docs/diagrams/05_процессы.md).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Бизнес-ошибки: статус и текст задаются в месте возникновения. */
    @ExceptionHandler(BusinessException.class)
    ProblemDetail handleBusiness(BusinessException ex) {
        return ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
    }

    /** Ошибки Bean Validation на теле запроса: detail = первое нарушение, errors = все. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        List<Map.Entry<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.entry(fe.getField(), fe.getDefaultMessage() == null ? "Заполните обязательные поля" : fe.getDefaultMessage()))
                .toList();
        return validationProblem(errors);
    }

    /** Ошибки валидации параметров запроса (аннотации на параметрах контроллера). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    ProblemDetail handleHandlerMethodValidation(HandlerMethodValidationException ex) {
        List<Map.Entry<String, String>> errors = ex.getAllErrors().stream()
                .map((MessageSourceResolvable r) -> Map.entry("request", r.getDefaultMessage() == null ? "Заполните обязательные поля" : r.getDefaultMessage()))
                .toList();
        return validationProblem(errors);
    }

    private ProblemDetail validationProblem(List<Map.Entry<String, String>> errors) {
        String detail = errors.isEmpty() ? "Заполните обязательные поля" : errors.getFirst().getValue();
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        Map<String, String> byField = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : errors) {
            byField.putIfAbsent(e.getKey(), e.getValue());
        }
        pd.setProperty("errors", byField);
        return pd;
    }

    /** Некорректное значение параметра пути/запроса (например, не-UUID). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Некорректное значение параметра: " + ex.getName());
    }

    /** Тело запроса не читается / не является корректным JSON. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Некорректное тело запроса");
    }

    /** Превышен размер загружаемого файла (лимит — 5 МБ на файл). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail handleMaxUpload(MaxUploadSizeExceededException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Файл больше 5 МБ");
    }

    /** Статический 404 от Spring (нет маппинга/ресурса). */
    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail handleNoResource(NoResourceFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ресурс не найден");
    }

    /** Нарушение ограничений БД (например, удаление участника, у которого есть тикеты). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Действие нарушает ограничения целостности данных");
    }

    /** Непредвиденные ошибки: 500 без деталей наружу, с логом. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Внутренняя ошибка сервера");
    }
}
