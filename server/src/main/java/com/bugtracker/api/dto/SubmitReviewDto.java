package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Передача тикета на проверку (сценарий 10, СП-2 этап 1):
 * релиз и ссылки на коммиты/MR обязательны — 400 «Укажите релиз и ссылки на MR».
 * Каждая ссылка — URL со схемой http(s):// (MR/коммит GitHub/GitLab), без
 * обращения к внешним API (промт 05).
 */
public record SubmitReviewDto(
        @NotBlank(message = "Укажите релиз и ссылки на MR")
        String release,
        @NotEmpty(message = "Укажите релиз и ссылки на MR")
        List<@Pattern(regexp = "^https?://\\S+$", message = "Укажите релиз и ссылки на MR") String> commitLinks
) {
}
