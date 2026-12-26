package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.DeadlineDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.PriorityDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.domain.FixVerdict;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Интеграционная проверка жизненного цикла тикета (промт 04): критический
 * сценарий по автомату состояний и запреты недопустимых переходов/прав.
 * Источники: docs/diagrams/03_состояния-тикета.md, 04_последовательности.md (СП-2),
 * 05_процессы.md (сценарии 5, 8, 9, 10), 02_варианты-использования.md (матрица).
 */
class TicketLifecycleIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String leadToken;
    private String testerToken;
    private String devToken;
    private String otherDevToken;
    private String outsiderToken;

    private String projectId;
    private String devMemberId;
    private String otherDevMemberId;
    private String testerMemberId;
    private String ticketId;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String testerNickname = "qa" + suffix;
        String devNickname = "dev" + suffix;
        String otherDevNickname = "dev2" + suffix;
        leadToken = register("lead" + suffix);
        testerToken = register(testerNickname);
        devToken = register(devNickname);
        otherDevToken = register(otherDevNickname);
        outsiderToken = register("ghost" + suffix);

        projectId = createProject(leadToken);
        testerMemberId = addMember(testerNickname, ProjectRole.TESTER);
        devMemberId = addMember(devNickname, ProjectRole.DEVELOPER);
        otherDevMemberId = addMember(otherDevNickname, ProjectRole.DEVELOPER);

        ticketId = createTicket();
    }

    @Test
    void criticalLifecycleScenario() throws Exception {
        // 1. Взять в работу (сценарий 9): CREATED → IN_PROGRESS, назначается текущий
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.IN_PROGRESS.name()))
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));

        // 2. Передать на проверку (сценарий 10): создаётся FixRecord PENDING, статус RESOLVED
        MvcResult submitted = mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitReviewDto(
                                "release-1.0.1", List.of("https://mr.example/1"), "Проверьте форму"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.RESOLVED.name()))
                .andExpect(jsonPath("$.fixRecords.length()").value(1))
                .andExpect(jsonPath("$.fixRecords[0].verdict").value(FixVerdict.PENDING.name()))
                .andExpect(jsonPath("$.fixRecords[0].author.memberId").value(devMemberId))
                .andExpect(jsonPath("$.fixRecords[0].developerComment").value("Проверьте форму"))
                .andExpect(jsonPath("$.fixRecords[0].tester").doesNotExist())
                .andReturn();
        JsonNode firstRecord = objectMapper.readTree(submitted.getResponse().getContentAsString())
                .get("fixRecords").get(0);
        String firstRecordId = firstRecord.get("id").asText();

        // 3. Вернуть тикет (сценарий 8): FixRecord → REJECTED, статус REOPENED; комментарий необязателен
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto("Баг воспроизводится"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.REOPENED.name()))
                .andExpect(jsonPath("$.fixRecords[0].id").value(firstRecordId))
                .andExpect(jsonPath("$.fixRecords[0].verdict").value(FixVerdict.REJECTED.name()))
                .andExpect(jsonPath("$.fixRecords[0].tester.memberId").value(testerMemberId))
                .andExpect(jsonPath("$.fixRecords[0].testerComment").value("Баг воспроизводится"))
                .andExpect(jsonPath("$.fixRecords[0].reviewedAt").isNotEmpty());

        // 4. Снова в работу и на проверку: вторая FixRecord PENDING
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.IN_PROGRESS.name()));
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1.0.2", List.of("https://mr.example/2")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.RESOLVED.name()))
                .andExpect(jsonPath("$.fixRecords.length()").value(2));

        // 5. Закрыть автором (СП-2 этап 2): FixRecord → APPROVED, статус CLOSED, closedAt
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.fixRecords[1].verdict").value(FixVerdict.APPROVED.name()))
                .andExpect(jsonPath("$.fixRecords[1].testerComment").doesNotExist());
    }

    @Test
    void teamLeadClosesFromCreatedWithoutFixRecord() throws Exception {
        // Автомат: «Активный тикет → Закрыт» от композита, FixRecord может отсутствовать
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.fixRecords.length()").value(0));
        // Повторное закрытие запрещено: «Закрыт» — финальное состояние
        mockMvc.perform(post("/tickets/" + ticketId + "/close").header("Authorization", bearer(leadToken)))
                .andExpect(status().isConflict());
    }

    @Test
    void fixRecordsHistoryAfterFullCycle() throws Exception {
        // Полный цикл: передал → вернул → передал → закрыл автором
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1.0.1",
                                        List.of("https://mr.example/101", "https://mr.example/102"),
                                        "Первая попытка"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto("Всё ещё воспроизводится"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1.0.2", List.of("https://github.com/org/repo/pull/7")))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto("Проверено, работает"))))
                .andExpect(status().isOk());

        // История отдельным эндпоинтом: обе записи, хронологический порядок (старые сверху)
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].release").value("release-1.0.1"))
                .andExpect(jsonPath("$[0].commitLinks.length()").value(2))
                .andExpect(jsonPath("$[0].commitLinks[0]").value("https://mr.example/101"))
                .andExpect(jsonPath("$[0].developerComment").value("Первая попытка"))
                .andExpect(jsonPath("$[0].verdict").value(FixVerdict.REJECTED.name()))
                .andExpect(jsonPath("$[0].author.memberId").value(devMemberId))
                .andExpect(jsonPath("$[0].tester.memberId").value(testerMemberId))
                .andExpect(jsonPath("$[0].testerComment").value("Всё ещё воспроизводится"))
                .andExpect(jsonPath("$[0].reviewedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].release").value("release-1.0.2"))
                .andExpect(jsonPath("$[1].commitLinks[0]").value("https://github.com/org/repo/pull/7"))
                .andExpect(jsonPath("$[1].verdict").value(FixVerdict.APPROVED.name()))
                .andExpect(jsonPath("$[1].testerComment").value("Проверено, работает"));

        // Неучастник историю не видит (право как на просмотр тикета)
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void commitLinksMustBeHttpUrls() throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        // Ссылка не URL-формата — 400 с понятным текстом
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("не ссылка")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Ссылка должна начинаться с http:// или https://"));
        // Схема отличная от http(s) — тоже 400
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("ftp://files.example/mr/1")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Ссылка должна начинаться с http:// или https://"));
        // Валидные MR/commit-ссылки проходят
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("http://gitlab.local/group/repo/-/merge_requests/1")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fixRecords[0].commitLinks[0]").value("http://gitlab.local/group/repo/-/merge_requests/1"));
    }

    @Test
    void takeToWorkViolations() throws Exception {
        // Тестировщик не берёт тикет в работу (матрица: право разработчика)
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        // Взятие из «В работе» недоступно (нет такого перехода)
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isConflict());
        // Исполнитель уже назначен и это не текущий пользователь — 409 (сценарий 9, предусловие)
        String secondTicketId = createTicket();
        mockMvc.perform(post("/tickets/" + secondTicketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + secondTicketId + "/take").header("Authorization", bearer(otherDevToken)))
                .andExpect(status().isConflict());
        // После закрытия тикет нельзя взять в работу
        mockMvc.perform(post("/tickets/" + secondTicketId + "/close").header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + secondTicketId + "/take").header("Authorization", bearer(otherDevToken)))
                .andExpect(status().isConflict());
    }

    @Test
    void submitForReviewAcceptsAllOptionalFieldsMissing() throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        // Пустое тело {} — все поля разработчика необязательны (решение №17)
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.RESOLVED.name()))
                .andExpect(jsonPath("$.fixRecords.length()").value(1))
                .andExpect(jsonPath("$.fixRecords[0].verdict").value(FixVerdict.PENDING.name()))
                .andExpect(jsonPath("$.fixRecords[0].release").doesNotExist())
                .andExpect(jsonPath("$.fixRecords[0].commitLinks.length()").value(0))
                .andExpect(jsonPath("$.fixRecords[0].developerComment").doesNotExist());
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].release").doesNotExist())
                .andExpect(jsonPath("$[0].commitLinks.length()").value(0))
                .andExpect(jsonPath("$[0].developerComment").doesNotExist());
    }

    @Test
    void submitForReviewRejectsTooLongRelease() throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1.0.12345", List.of("https://mr.example/1")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Релиз слишком длинный (максимум 15 символов)"))
                .andExpect(jsonPath("$.errors.release").value("Релиз слишком длинный (максимум 15 символов)"));
        // Ровно 15 символов — допустимая длина релиза
        String exactly15 = "123456789012345";
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto(exactly15, List.of("https://mr.example/1")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fixRecords[0].release").value(exactly15));
    }

    @Test
    void submitForReviewViolations() throws Exception {
        // Только назначенный исполнитель (СП-2, шаги 5–7)
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(otherDevToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isForbidden());
        // Из статуса «Создан» (исполнитель не назначен) — не назначенный исполнитель: 403
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isForbidden());
        // Поля разработчика необязательны — проверка обязательности убрана (решение №17)
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        // Перепрыгивание статусов: повторная передача из «Возвращён» (assigned == dev) — 409
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isOk());
        // Из «Исправлен» забрать тикет обратно нельзя — только после возврата тестировщиком
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isConflict());
    }

    @Test
    void reopenAndAuthorCloseViolations() throws Exception {
        // Возврат не автором (разработчиком) запрещён
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isForbidden());
        // Возврат из статуса «Создан» недоступен (нужно «Исправлен»)
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isConflict());
        // Закрытие автором возможно только из «Исправлен»
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isForbidden());
        // Разработчик не закрывает тикет
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isForbidden());
        // Полный путь до «Исправлен», возврат без комментария (решение №1 — поле опционально)
        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1", List.of("https://mr.example/0")))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(" "))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.REOPENED.name()))
                .andExpect(jsonPath("$.fixRecords[0].testerComment").doesNotExist());
    }

    @Test
    void assignDeveloperByTeamLeadOnly() throws Exception {
        // Тестировщик не назначает ответственного (матрица: тимлид)
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isForbidden());
        // Ответственный — только участник с ролью DEVELOPER (сценарий 5)
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(UUID.fromString(testerMemberId)))))
                .andExpect(status().isBadRequest());
        // Тимлид назначает разработчика и может «Оставить пустым»
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned").doesNotExist());
    }

    @Test
    void deadlineRejectsValuesOutsideAllowedRange() throws Exception {
        // Срок не может быть в древности или далёком будущем (решение №25)
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(java.time.LocalDateTime.parse("0965-03-22T00:00:00")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("2000")))
                .andExpect(jsonPath("$.errors.deadline", containsString("2000")));
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(java.time.LocalDateTime.parse("2200-01-01T00:00:00")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("2100")));
        // Границы диапазона и снятие срока (null) допустимы
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(java.time.LocalDateTime.parse("2000-01-01T00:00:00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value("2000-01-01T00:00:00"));
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(java.time.LocalDateTime.parse("2100-12-31T23:59:59")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value("2100-12-31T23:59:59"));
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeadlineDto(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").doesNotExist());
    }

    @Test
    void deadlineByTeamLeadOrAuthorTesterPriorityByTeamLeadOnly() throws Exception {
        // Автор-тестировщик назначает срок, но не меняет приоритет
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(java.time.LocalDateTime.parse("2026-11-30T18:00:00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value("2026-11-30T18:00:00"));
        mockMvc.perform(post("/tickets/" + ticketId + "/priority")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.HIGH))))
                .andExpect(status().isForbidden());
        // Тимлид назначает и срок, и приоритет
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeadlineDto(java.time.LocalDateTime.parse("2026-12-01T18:00:00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value("2026-12-01T18:00:00"));
        mockMvc.perform(post("/tickets/" + ticketId + "/priority")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.HIGH))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value(TicketPriority.HIGH.name()));
        // Отдельное действие /priority по-прежнему только для тимлида,
        // но в редактировании автор-тестировщик может поменять приоритет вместе с полями
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateTicketDto("Новое название", "описание", TicketPriority.LOW))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value(TicketPriority.LOW.name()));
    }

    @Test
    void closedTicketRejectsEdits() throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/close").header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());
        // Сценарий 7: статус ≠ «Закрыт» — предусловие редактирования
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateTicketDto("Поздно", "нет", TicketPriority.HIGH))))
                .andExpect(status().isConflict());
        // Назначение ответственного и приоритет на закрытом тикете запрещены
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/tickets/" + ticketId + "/priority")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.HIGH))))
                .andExpect(status().isConflict());
    }

    /** Регистрирует пользователя с уникальным email и возвращает его JWT. */
    private String register(String nickname) throws Exception {
        String email = nickname + "@test.local";
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterDto(email, nickname, "password123"))))
                .andExpect(status().isCreated());
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginDto(email, "password123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String createProject(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectDto("Проект цикла", "описание"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String addMember(String nickname, ProjectRole role) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddMemberDto(nickname + "@test.local", Set.of(role)))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createTicket() throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Lifecycle bug", "Кнопка не работает", TicketPriority.MEDIUM))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
