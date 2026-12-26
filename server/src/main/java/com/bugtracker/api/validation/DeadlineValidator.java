package com.bugtracker.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDateTime;

/** Проверка нижней границы срока тикета: не раньше 2000-01-01 00:00. */
public class DeadlineValidator implements ConstraintValidator<ValidDeadline, LocalDateTime> {

    public static final LocalDateTime MIN_DEADLINE = LocalDateTime.of(2000, 1, 1, 0, 0);

    @Override
    public boolean isValid(LocalDateTime value, ConstraintValidatorContext context) {
        return value == null || !value.isBefore(MIN_DEADLINE);
    }
}
