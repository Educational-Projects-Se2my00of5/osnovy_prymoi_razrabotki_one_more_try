package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Передача тикета на проверку (сценарий 10, СП-2 этап 1):
 * релиз и ссылки на коммиты/MR обязательны — 400 «Укажите релиз и ссылки на MR».
 */
public record SubmitReviewDto(
        @NotBlank(message = "Укажите релиз и ссылки на MR")
        String release,
        @NotEmpty(message = "Укажите релиз и ссылки на MR")
        List<String> commitLinks
) {
}
