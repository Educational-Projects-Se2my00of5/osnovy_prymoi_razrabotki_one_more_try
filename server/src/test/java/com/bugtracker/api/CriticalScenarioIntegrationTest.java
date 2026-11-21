package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.domain.FixVerdict;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Критический сценарий промта 08 (СП-2) одним сквозным тестом: создание
 * проекта, участники, тикет с файлом, взятие в работу, передача на проверку,
 * возврат без комментария, повторный цикл и закрытие. На каждом шаге
 * проверяются статусы, вердикты FixRecord и 403 для ролей вне матрицы прав
 * (docs/diagrams/02_варианты-использования.md, 03_состояния-тикета.md).
 */
class CriticalScenarioIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void bugLifecycleFromCreationToClosure() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String leadNickname = "lead" + suffix;
        String testerNickname = "tester" + suffix;
        String otherTesterNickname = "tester2" + suffix;
        String devNickname = "dev" + suffix;
        String otherDevNickname = "dev2" + suffix;
        String outsiderNickname = "ghost" + suffix;

        // 1. Все действующие лица зарегистрированы и авторизованы
        String leadToken = register(leadNickname);
        String testerToken = register(testerNickname);
        String otherTesterToken = register(otherTesterNickname);
        String devToken = register(devNickname);
        String otherDevToken = register(otherDevNickname);
        String outsiderToken = register(outsiderNickname);

        // 2. Тимлид создаёт проект; создатель автоматически получает роль «Тимлид»
        String projectId = createProject(leadToken);
        mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].user.nickname").value(leadNickname))
                .andExpect(jsonPath("$[0].roles[0]").value(ProjectRole.TEAM_LEAD.name()));

        // 3. Тимлид добавляет тестировщиков и разработчиков
        String testerMemberId = addMember(projectId, leadToken, testerNickname, ProjectRole.TESTER);
        addMember(projectId, leadToken, otherTesterNickname, ProjectRole.TESTER);
        String devMemberId = addMember(projectId, leadToken, devNickname, ProjectRole.DEVELOPER);
        addMember(projectId, leadToken, otherDevNickname, ProjectRole.DEVELOPER);

        // 403: управлять участниками может только тимлид
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto(outsiderNickname + "@test.local", Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isForbidden());

        // 4. Тестировщик создаёт тикет
        MvcResult ticketResult = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateTicketDto(
                                "Кнопка «Сохранить» не работает",
                                "Открыть форму, изменить название, нажать «Сохранить»",
                                TicketPriority.HIGH))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(TicketStatus.CREATED.name()))
                .andExpect(jsonPath("$.priority").value(TicketPriority.HIGH.name()))
                .andExpect(jsonPath("$.author.nickname").value(testerNickname))
                .andExpect(jsonPath("$.assigned").doesNotExist())
                .andExpect(jsonPath("$.number").isNumber())
                .andReturn();
        String ticketId = objectMapper.readTree(ticketResult.getResponse().getContentAsString())
                .get("id").asText();

        // 403: создавать тикеты могут только тестировщики
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Тикет разработчика", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Тикет тимлида", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());

        // 5. Тестировщик прикладывает файл; вложение видно в карточке
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "screenshot.png", "image/png",
                                "скриншот бага".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("screenshot.png"));
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attachments.length()").value(1));
        // 403: прикреплять файлы может только автор-тестировщик
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "dev.log", "text/plain", "x".getBytes()))
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());

        // 401 без токена и 403 для не-участника проекта
        mockMvc.perform(get("/tickets/" + ticketId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());

        // 6. Разработчик берёт тикет в работу
        // 403: взять тикет может только разработчик
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.IN_PROGRESS.name()))
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));

        // 7. Передача на проверку: 403 для чужих, 400 без релиза и ссылок
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("v1.0.0", List.of("https://gitlab.example/mr/1")))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(otherDevToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("v1.0.0", List.of("https://gitlab.example/mr/1")))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto(" ", List.of("https://gitlab.example/mr/1")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Укажите релиз"));
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("v1.0.0", List.of()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Укажите ссылки на коммиты/MR"));

        MvcResult firstSubmit = mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("v1.0.0", List.of("https://gitlab.example/mr/1")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.RESOLVED.name()))
                .andExpect(jsonPath("$.fixRecords.length()").value(1))
                .andExpect(jsonPath("$.fixRecords[0].verdict").value(FixVerdict.PENDING.name()))
                .andExpect(jsonPath("$.fixRecords[0].release").value("v1.0.0"))
                .andExpect(jsonPath("$.fixRecords[0].author.memberId").value(devMemberId))
                .andExpect(jsonPath("$.fixRecords[0].tester").doesNotExist())
                .andReturn();
        String firstRecordId = objectMapper.readTree(firstSubmit.getResponse().getContentAsString())
                .get("fixRecords").get(0).get("id").asText();

        // 403: закрыть «Исправлен» может только автор-тестировщик, не разработчик
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());

        // 8. Тестировщик возвращает тикет без комментария (комментарий необязателен)
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(otherTesterToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto(null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.REOPENED.name()))
                .andExpect(jsonPath("$.fixRecords[0].id").value(firstRecordId))
                .andExpect(jsonPath("$.fixRecords[0].verdict").value(FixVerdict.REJECTED.name()))
                .andExpect(jsonPath("$.fixRecords[0].tester.memberId").value(testerMemberId))
                .andExpect(jsonPath("$.fixRecords[0].testerComment").doesNotExist());

        // 9. Разработчик снова берёт тикет и передаёт исправление
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.IN_PROGRESS.name()));
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("v1.0.1", List.of("https://github.com/org/repo/pull/8")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.RESOLVED.name()))
                .andExpect(jsonPath("$.fixRecords.length()").value(2))
                .andExpect(jsonPath("$.fixRecords[1].verdict").value(FixVerdict.PENDING.name()));

        // 10. Тестировщик закрывает тикет с комментарием; вердикт APPROVED
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(otherTesterToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TesterCommentDto("Проверено, баг исправлен"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()))
                .andExpect(jsonPath("$.closedAt").isNotEmpty())
                .andExpect(jsonPath("$.fixRecords[1].verdict").value(FixVerdict.APPROVED.name()))
                .andExpect(jsonPath("$.fixRecords[1].tester.memberId").value(testerMemberId))
                .andExpect(jsonPath("$.fixRecords[1].testerComment").value("Проверено, баг исправлен"));

        // 11. «Закрыт» — финальное состояние: переходы недоступны
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isConflict());
        // Повторное закрытие тимлидом — 409; тестировщик без роли тимлида получает 403
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());

        // 12. История исправлений: два вердикта в хронологическом порядке
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].release").value("v1.0.0"))
                .andExpect(jsonPath("$[0].commitLinks[0]").value("https://gitlab.example/mr/1"))
                .andExpect(jsonPath("$[0].verdict").value(FixVerdict.REJECTED.name()))
                .andExpect(jsonPath("$[0].testerComment").doesNotExist())
                .andExpect(jsonPath("$[1].release").value("v1.0.1"))
                .andExpect(jsonPath("$[1].commitLinks[0]").value("https://github.com/org/repo/pull/8"))
                .andExpect(jsonPath("$[1].verdict").value(FixVerdict.APPROVED.name()))
                .andExpect(jsonPath("$[1].testerComment").value("Проверено, баг исправлен"));
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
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

    private String createProject(String leadToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProjectDto("Проект сквозного сценария", "Проверка жизненного цикла"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String addMember(String projectId, String leadToken, String nickname, ProjectRole role) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddMemberDto(nickname + "@test.local", Set.of(role)))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
