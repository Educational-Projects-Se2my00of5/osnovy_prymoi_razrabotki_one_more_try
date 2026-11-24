package com.bugtracker.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Передача тикета на проверку (сценарий 10, СП-2 этап 1):
 * релиз и ссылки на коммиты/MR обязательны; сообщения валидации раздельные,
 * чтобы клиент показывал, что именно не заполнено. Каждая ссылка — URL со
 * схемой http(s):// (MR/коммит GitHub/GitLab), без обращения к внешним API.
 */
public record SubmitReviewDto(
        @NotBlank(message = "Укажите релиз")
        String release,
        @NotEmpty(message = "Укажите ссылки на коммиты/MR")
        List<@Pattern(regexp = "^https?://\\S+$",
                message = "Ссылка должна начинаться с http:// или https://") String> commitLinks
) {
}
