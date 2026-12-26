package com.bugtracker.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Допустимый срок тикета — не раньше 2000 года (решение №25);
 * null разрешён и означает «срок не задан / снять срок».
 */
@Documented
@Constraint(validatedBy = DeadlineValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDeadline {

    String message() default "Срок должен быть не раньше 2000 года";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
