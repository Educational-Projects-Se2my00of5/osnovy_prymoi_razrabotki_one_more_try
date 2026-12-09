package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.DeadlineDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.PriorityDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.api.dto.UpdateProjectDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.support.AbstractIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Smoke-контур REST API (промт 08): регистрация и вход, CRUD проекта,
 * участников и тикета, вложения, фильтр реестра и базовая матрица прав
 * (401 без токена, 403 для чужих ролей).
 */
class ApiSmokeIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    @Test
    void projectMemberAndTicketCrudSmoke() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String leadNickname = "lead" + suffix;
        String testerNickname = "tester" + suffix;
        String devNickname = "dev" + suffix;
        String leadToken = register(leadNickname);
        String testerToken = register(testerNickname);
        String devToken = register(devNickname);

        // Список проектов доступен любому авторизованному пользователю
        mockMvc.perform(get("/projects").header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());

        // Создание проекта: создатель автоматически становится тимлидом
        MvcResult projectCreated = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProjectDto("Smoke-проект", "Проверка CRUD"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Smoke-проект"))
                .andReturn();
        String projectId = objectMapper.readTree(projectCreated.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(get("/projects/" + projectId).header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Smoke-проект"));

        mockMvc.perform(put("/projects/" + projectId)
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProjectDto("Smoke-проект 2", "Описание обновлено"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Smoke-проект 2"));

        // Участники: добавление, чтение, изменение ролей
        String testerMemberId = addMember(projectId, leadToken, testerNickname, ProjectRole.TESTER);
        String devMemberId = addMember(projectId, leadToken, devNickname, ProjectRole.DEVELOPER);
        mockMvc.perform(get("/projects/" + projectId + "/members").header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(put("/projects/" + projectId + "/members/" + devMemberId + "/roles")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateMemberRolesDto(Set.of(ProjectRole.DEVELOPER, ProjectRole.TESTER)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2));

        // Тикет создаёт тестировщик; сквозной номер присваивается сервером
        MvcResult ticketCreated = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Smoke-баг", "Шаги воспроизведения", TicketPriority.HIGH))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.author.nickname").value(testerNickname))
                .andExpect(jsonPath("$.number").isNumber())
                .andReturn();
        String ticketId = objectMapper.readTree(ticketCreated.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Smoke-баг"));

        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateTicketDto("Smoke-баг 2", "Шаги обновлены", TicketPriority.HIGH))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Smoke-баг 2"));

        // Вложения: загрузка автором и чтение списка
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "log.txt", "text/plain",
                                "лог ошибки".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("log.txt"));
        mockMvc.perform(get("/tickets/" + ticketId + "/attachments").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Лимит на одно вложение — 5 МБ
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "big.bin", "application/octet-stream",
                                new byte[5 * 1024 * 1024 + 1]))
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("5 МБ")));

        // Реестр: фильтр по статусу и поиск по названию
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", "CREATED")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("query", "Smoke")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Тимлид: ответственный, дедлайн, приоритет
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DeadlineDto(LocalDateTime.parse("2026-12-31T18:00:00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadline").value("2026-12-31T18:00:00"));
        mockMvc.perform(post("/tickets/" + ticketId + "/priority")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.LOW))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("LOW"));

        // Тест живёт в одной транзакции, а в проде у каждого запроса свой persistence
        // context. Перед удалением тикета сбрасываем и чистим контекст: иначе
        // загруженные ранее Attachment ссылаются на удаляемый Ticket и ломают flush.
        entityManager.flush();
        entityManager.clear();
        mockMvc.perform(delete("/tickets/" + ticketId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNotFound());
        // После удаления тикета в контексте остаётся removed-сущность — чистим ещё раз
        entityManager.flush();
        entityManager.clear();
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + testerMemberId)
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/projects/" + projectId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/projects/" + projectId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    void authorizationSmoke() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String leadToken = register("lead" + suffix);
        String testerToken = register("tester" + suffix);
        String devToken = register("dev" + suffix);
        String outsiderToken = register("ghost" + suffix);

        String projectId = createProject(leadToken);
        addMember(projectId, leadToken, "tester" + suffix, ProjectRole.TESTER);
        addMember(projectId, leadToken, "dev" + suffix, ProjectRole.DEVELOPER);
        String ticketId = createTicket(projectId, testerToken);

        // 401 — без токена и с некорректным токеном
        mockMvc.perform(get("/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/projects").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/tickets/" + ticketId)).andExpect(status().isUnauthorized());

        // 403 — пользователь не участник проекта
        mockMvc.perform(get("/projects/" + projectId + "/members").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/projects/" + projectId + "/tickets").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());

        // Проверки прав по матрице: 403 вне роли; срок доступен автору-тестировщику
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto("nobody" + suffix + "@test.local", Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Чужой тикет", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Тикет тимлида", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignDeveloperDto(null))))
                .andExpect(status().isForbidden());
        // Автор-тестировщик может назначить срок, но приоритет — только тимлид
        mockMvc.perform(post("/tickets/" + ticketId + "/deadline")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DeadlineDto(null))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/priority")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.HIGH))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/close").header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/tickets/" + ticketId).header("Authorization", bearer(testerToken)))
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
                                new CreateProjectDto("Проект smoke", "Описание"))))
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

    private String createTicket(String projectId, String testerToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Тикет smoke", "Описание", TicketPriority.MEDIUM))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
