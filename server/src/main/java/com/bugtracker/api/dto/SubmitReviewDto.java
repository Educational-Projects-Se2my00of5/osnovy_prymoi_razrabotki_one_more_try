package com.bugtracker.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Передача тикета на проверку (сценарий 10, СП-2 этап 1):
 * релиз, ссылки на коммиты/MR и комментарий разработчика необязательны
 * (решение №17) — не для каждого тикета нужны релиз или исправление.
 * Релиз — короткая метка версии, не длиннее 15 символов: длинный текст
 * (например, случайно вписанный комментарий) переносится в developer_comment
 * миграцией V4. Если ссылки указаны, каждая должна быть URL со схемой http(s)://
 * (MR/коммит GitHub/GitLab), без обращения к внешним API.
 */
public record SubmitReviewDto(
        @Size(max = 15, message = "Релиз слишком длинный (максимум 15 символов)")
        String release,
        List<@Pattern(regexp = "^https?://\\S+$",
                message = "Ссылка должна начинаться с http:// или https://") String> commitLinks,
        String developerComment
) {
    /** Удобная форма без комментария разработчика (для тестов и существующих клиентов). */
    public SubmitReviewDto(String release, List<String> commitLinks) {
        this(release, commitLinks, null);
    }
}
