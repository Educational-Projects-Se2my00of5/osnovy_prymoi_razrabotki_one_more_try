package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.api.dto.UpdateMemberRolesDto;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.support.AbstractIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Интеграционная проверка смены ролей участника (баг #5):
 * потеря DEVELOPER снимает ответственного и возвращает «В работе» в «Создан»,
 * потеря TESTER запрещена, пока у участника есть незакрытые авторские тикеты.
 */
class RoleChangeIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private String leadToken;
    private String testerToken;
    private String devToken;

    private String projectId;
    private String testerMemberId;
    private String devMemberId;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String testerNickname = "qa" + suffix;
        String devNickname = "dev" + suffix;
        leadToken = register("lead" + suffix);
        testerToken = register(testerNickname);
        devToken = register(devNickname);

        projectId = createProject(leadToken);
        testerMemberId = addMember(projectId, testerNickname, ProjectRole.TESTER);
        devMemberId = addMember(projectId, devNickname, ProjectRole.DEVELOPER);
    }

    @Test
    void removingDeveloperRoleUnassignsTicketsAndResetsInProgressToCreated() throws Exception {
        // Тикет, назначенный на разработчика, но ещё не взятый в работу (CREATED)
        String createdAssignedId = createTicket(projectId, testerToken, "Назначен, но не взят");
        assignDeveloper(createdAssignedId, devMemberId);

        // Тикет «В работе» — после потери роли станет «Создан»
        String inProgressId = createTicket(projectId, testerToken, "В работе");
        takeToWork(inProgressId);

        // Тикет «Исправлен» — статус не меняется
        String resolvedId = createTicket(projectId, testerToken, "Исправлен");
        takeToWork(resolvedId);
        submitForReview(resolvedId);

        // Тикет «Возвращён» — статус не меняется
        String reopenedId = createTicket(projectId, testerToken, "Возвращён");
        takeToWork(reopenedId);
        submitForReview(reopenedId);
        mockMvc.perform(post("/tickets/" + reopenedId + "/reopen")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto("Баг воспроизводится"))))
                .andExpect(status().isOk());

        // Закрытый тикет с назначенным разработчиком — статус не меняется, ответственный снимается
        String closedId = createTicket(projectId, testerToken, "Закрыт");
        assignDeveloper(closedId, devMemberId);
        mockMvc.perform(post("/tickets/" + closedId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());

        // Разработчик становится тестировщиком (роль DEVELOPER теряется)
        mockMvc.perform(put("/projects/" + projectId + "/members/" + devMemberId + "/roles")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateMemberRolesDto(Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.inProgressCount").value(0));

        // Запросы ниже идут в той же транзакции теста — сбрасываем устаревший persistence context
        entityManager.flush();
        entityManager.clear();

        expectTicketWithoutAssigned(createdAssignedId, TicketStatus.CREATED);
        expectTicketWithoutAssigned(inProgressId, TicketStatus.CREATED);
        expectTicketWithoutAssigned(resolvedId, TicketStatus.RESOLVED);
        expectTicketWithoutAssigned(reopenedId, TicketStatus.REOPENED);
        expectTicketWithoutAssigned(closedId, TicketStatus.CLOSED);

        // В списке участников счётчик «В работе» у бывшего разработчика тоже обнулился
        mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + devMemberId + "')].inProgressCount").value(contains(0)));
    }

    @Test
    void removingTesterRoleIsBlockedWhileOpenAuthoredTicketsExist() throws Exception {
        String ticketId = createTicket(projectId, testerToken, "Открытый тикет автора");

        // Пока есть незакрытый авторский тикет, снять роль TESTER нельзя
        updateRoles(testerMemberId, Set.of(ProjectRole.DEVELOPER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("Нельзя снять роль тестировщика")));

        // Роли и тикет не изменились
        mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + testerMemberId + "')].roles[*]").value(hasItem("TESTER")))
                .andExpect(jsonPath("$[?(@.id=='" + testerMemberId + "')].roles[*]").value(not(hasItem("DEVELOPER"))));
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.author.memberId").value(testerMemberId));

        // Закрываем авторский тикет — после этого роль TESTER снять можно
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()));
        updateRoles(testerMemberId, Set.of(ProjectRole.DEVELOPER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value(ProjectRole.DEVELOPER.name()));

        // Участник без авторских тикетов может потерять роль TESTER без ограничений
        String freeTesterNickname = "qa2" + UUID.randomUUID().toString().substring(0, 8);
        register(freeTesterNickname);
        String freeTesterMemberId = addMember(projectId, freeTesterNickname, ProjectRole.TESTER);
        updateRoles(freeTesterMemberId, Set.of(ProjectRole.DEVELOPER))
                .andExpect(status().isOk());
    }

    private void expectTicketWithoutAssigned(String ticketId, TicketStatus expectedStatus) throws Exception {
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expectedStatus.name()))
                .andExpect(jsonPath("$.assigned").doesNotExist());
    }

    private void assignDeveloper(String ticketId, String memberId) throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignDeveloperDto(UUID.fromString(memberId)))))
                .andExpect(status().isOk());
    }

    private void takeToWork(String ticketId) throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
    }

    private void submitForReview(String ticketId) throws Exception {
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto(null, List.of()))))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions updateRoles(String memberId,
                                                                            Set<ProjectRole> roles) throws Exception {
        return mockMvc.perform(put("/projects/" + projectId + "/members/" + memberId + "/roles")
                .header("Authorization", bearer(leadToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new UpdateMemberRolesDto(roles))));
    }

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
                        .content(objectMapper.writeValueAsString(new CreateProjectDto("Проект ролей", "описание"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String addMember(String projectId, String nickname, ProjectRole role) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto(nickname + "@test.local", Set.of(role)))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createTicket(String projectId, String authorToken, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(authorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto(title, "Шаги воспроизведения", TicketPriority.MEDIUM))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
