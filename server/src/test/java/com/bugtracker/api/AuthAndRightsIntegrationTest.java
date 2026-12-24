package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.api.dto.UpdateProjectDto;
import com.bugtracker.api.dto.UpdateTicketDto;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.support.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Интеграционная проверка аутентификации (register/login/JWT) и матрицы прав
 * из docs/diagrams/02_варианты-использования.md. Данные создаются внутри
 * тестовой транзакции и откатываются после каждого метода.
 */
class AuthAndRightsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String leadToken;        // тимлид проекта
    private String testerToken;      // тестировщик, автор тикета
    private String otherTesterToken; // тестировщик, не автор тикета
    private String devToken;         // разработчик
    private String outsiderToken;    // зарегистрирован, но не участник проекта

    private String leadNickname;
    private String testerNickname;
    private String devNickname;

    private String projectId;
    private String leadMemberId;
    private String testerMemberId;
    private String devMemberId;
    private String ticketId;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        leadNickname = "lead" + suffix;
        testerNickname = "tester" + suffix;
        String otherTesterNickname = "tester2" + suffix;
        devNickname = "dev" + suffix;
        leadToken = register(leadNickname);
        testerToken = register(testerNickname);
        otherTesterToken = register(otherTesterNickname);
        devToken = register(devNickname);
        outsiderToken = register("ghost" + suffix);

        projectId = createProject(leadToken);
        leadMemberId = findMemberId(leadNickname);
        testerMemberId = addMember(testerNickname, ProjectRole.TESTER);
        addMember(otherTesterNickname, ProjectRole.TESTER);
        devMemberId = addMember(devNickname, ProjectRole.DEVELOPER);

        ticketId = createTicket(testerToken);
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        RegisterDto duplicate = new RegisterDto(leadNickname + "@test.local", "anotherNick", "password123");
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict());
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginDto(leadNickname + "@test.local", "wrong-password"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsRequireToken() throws Exception {
        mockMvc.perform(get("/projects"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/projects").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/projects/" + projectId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonMemberIsForbidden() throws Exception {
        // список проектов доступен авторизованному, но чужие проекты в него не попадают
        mockMvc.perform(get("/projects").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        // карточка проекта по прямой ссылке пока доступна (права на чтение не ограничены)
        mockMvc.perform(get("/projects/" + projectId).header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isOk());
        // участники, тикеты, карточка тикета — только участникам
        mockMvc.perform(get("/projects/" + projectId + "/members").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/projects/" + projectId + "/tickets").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(outsiderToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Ghost ticket", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
    }

    @Test
    void projectsListShowsOnlyOwnProjects() throws Exception {
        // тимлид видит созданный проект
        mockMvc.perform(get("/projects").header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(projectId));
        // после добавления в участники проект появляется в списке
        String outsiderNickname = "ghost" + UUID.randomUUID().toString().substring(0, 8);
        String outsiderToken = register(outsiderNickname);
        mockMvc.perform(get("/projects").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        addMember(outsiderNickname, ProjectRole.TESTER);
        mockMvc.perform(get("/projects").header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void addMemberByEmail() throws Exception {
        String extraNickname = "extra" + UUID.randomUUID().toString().substring(0, 8);
        String extraEmail = extraNickname + "@test.local";
        register(extraNickname);

        // добавление существующего пользователя по email
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto(extraEmail, Set.of(ProjectRole.DEVELOPER)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(extraEmail));
        // повторное добавление — 409
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto(extraEmail, Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isConflict());
        // неизвестный email — 404 с понятным текстом
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto("nobody@test.local", Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Пользователь с таким email не найден"));
        // некорректный email — 400
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto("not-an-email", Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Некорректный email"));
    }

    @Test
    void membersCanViewTicketsAndParticipants() throws Exception {
        mockMvc.perform(get("/projects/" + projectId + "/members").header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/projects/" + projectId + "/tickets").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/tickets/" + ticketId + "/attachments").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
    }

    @Test
    void onlyTesterCreatesTickets() throws Exception {
        // другой тестировщик может создать тикет
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(otherTesterToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Second bug", "x", TicketPriority.LOW))))
                .andExpect(status().isCreated());
        // разработчик не может
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Dev ticket", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
        // тимлид не может
        mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Lead ticket", "x", TicketPriority.LOW))))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyAuthorTesterEditsTicket() throws Exception {
        UpdateTicketDto update = new UpdateTicketDto("Updated", "updated desc", TicketPriority.MEDIUM);
        // автор-тестировщик — ок
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());
        // тестировщик, но не автор — запрет
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(otherTesterToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
        // разработчик — запрет
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
        // тимлид — запрет (матрица: редактирование только у тестировщика-автора)
        mockMvc.perform(put("/tickets/" + ticketId)
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyTeamLeadDeletesTicket() throws Exception {
        mockMvc.perform(delete("/tickets/" + ticketId).header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/tickets/" + ticketId).header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/tickets/" + ticketId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void onlyTeamLeadManagesMembers() throws Exception {
        // тестировщик не добавляет участников
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto("newbie@test.local", Set.of(ProjectRole.DEVELOPER)))))
                .andExpect(status().isForbidden());
        // тестировщик не меняет роли
        mockMvc.perform(put("/projects/" + projectId + "/members/" + devMemberId + "/roles")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateMemberRolesDto(Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isForbidden());
        // тестировщик не удаляет участника
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + devMemberId)
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        // тимлид добавляет и удаляет участника
        String extraNickname = "extra" + UUID.randomUUID().toString().substring(0, 8);
        register(extraNickname);
        String extraMemberId = addMember(extraNickname, ProjectRole.DEVELOPER);
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + extraMemberId)
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void memberCanDeleteSelfButNotOthers() throws Exception {
        // разработчик не может удалить тимлида (не тимлид и не self)
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + leadMemberId)
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());
        // разработчик может удалить себя (решение №6)
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + devMemberId)
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isNoContent());
    }

    @Test
    void lastTeamLeadIsProtected() throws Exception {
        // последний тимлид не может удалить себя
        mockMvc.perform(delete("/projects/" + projectId + "/members/" + leadMemberId)
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isBadRequest());
        // и не может снять с себя роль тимлида
        mockMvc.perform(put("/projects/" + projectId + "/members/" + leadMemberId + "/roles")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateMemberRolesDto(Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyAuthorTesterUploadsAttachments() throws Exception {
        // автор-тестировщик загружает файл
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "log.txt", "text/plain", "hello".getBytes()))
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isCreated());
        // тимлид не может (не автор-тестировщик)
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "log2.txt", "text/plain", "x".getBytes()))
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void cannotUploadToClosedTicket() throws Exception {
        // Тимлид закрывает тикет из активного статуса
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());
        // Автор-тестировщик больше не может прикреплять файлы: закрытый тикет не редактируется
        mockMvc.perform(multipart("/tickets/" + ticketId + "/attachments")
                        .file(new MockMultipartFile("files", "late.log", "text/plain", "x".getBytes()))
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isConflict());
    }

    @Test
    void teamLeadManagesProjectOthersDoNot() throws Exception {
        UpdateProjectDto update = new UpdateProjectDto("Новое имя", "новое описание");
        mockMvc.perform(put("/projects/" + projectId)
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/projects/" + projectId)
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk());
    }

    @Test
    void duplicateProjectTitleIsRejected() throws Exception {
        // Название проекта уникально без учёта регистра (баг «Одинаковые названия проектов»)
        mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProjectDto("проект прав", "дубль"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Проект с таким названием уже существует"));

        // Свой проект можно сохранить с прежним названием (в т.ч. в другом регистре)
        mockMvc.perform(put("/projects/" + projectId)
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProjectDto("ПРОЕКТ ПРАВ", "описание"))))
                .andExpect(status().isOk());

        // Переименовать другой проект в уже занятое название нельзя
        MvcResult other = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProjectDto("Другой проект", "описание"))))
                .andExpect(status().isCreated())
                .andReturn();
        String otherId = objectMapper.readTree(other.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(put("/projects/" + otherId)
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProjectDto("Проект прав", "описание"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Проект с таким названием уже существует"));
    }

    @Test
    void teamLeadDeletesProject() throws Exception {
        mockMvc.perform(delete("/projects/" + projectId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/projects/" + projectId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isNotFound());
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
                        .content(objectMapper.writeValueAsString(new CreateProjectDto("Проект прав", "описание"))))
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

    private String findMemberId(String nickname) throws Exception {
        MvcResult result = mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode member : objectMapper.readTree(result.getResponse().getContentAsString())) {
            if (member.get("user").get("nickname").asText().equals(nickname)) {
                return member.get("id").asText();
            }
        }
        throw new IllegalStateException("Участник не найден: " + nickname);
    }

    private String createTicket(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Sample bug", "Кнопка не работает", TicketPriority.HIGH))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
