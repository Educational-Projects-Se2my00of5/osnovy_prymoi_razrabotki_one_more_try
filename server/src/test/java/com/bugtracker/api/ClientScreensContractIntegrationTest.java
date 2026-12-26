package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.AssignDeveloperDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.PriorityDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.SubmitReviewDto;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Контракты, добавленные под макеты промта 07: сквозной номер тикета,
 * счётчики проектов и участников, фильтр по статусу, «назначить на себя».
 * Каждый тест откатывается вместе с транзакцией.
 */
class ClientScreensContractIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String leadToken;
    private String testerToken;
    private String devToken;
    private String otherDevToken;
    private String outsiderToken;
    private String testerNickname;

    private String projectId;
    private String devMemberId;
    private String otherDevMemberId;
    private String ticketId;
    private long ticketNumber;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        testerNickname = "qa" + suffix;
        String devNickname = "dev" + suffix;
        String otherDevNickname = "dev2" + suffix;
        leadToken = register("lead" + suffix);
        testerToken = register(testerNickname);
        devToken = register(devNickname);
        otherDevToken = register(otherDevNickname);
        outsiderToken = register("ghost" + suffix);

        projectId = createProject();
        addMember(testerNickname, ProjectRole.TESTER);
        devMemberId = addMember(devNickname, ProjectRole.DEVELOPER);
        otherDevMemberId = addMember(otherDevNickname, ProjectRole.DEVELOPER);

        JsonNode ticket = createTicket("Нумеруемый баг");
        ticketId = ticket.get("id").asText();
        ticketNumber = ticket.get("number").asLong();
    }

    @Test
    void ticketNumberIsAssignedAndExposed() throws Exception {
        // Номер есть в ответе создания и в карточке тикета
        assertNotNull(ticketNumber);
        mockMvc.perform(get("/tickets/" + ticketId).header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(ticketNumber));

        // Следующий тикет получает следующий номер, номера уникальны
        JsonNode nextTicket = createTicket("Второй баг");
        assertEquals(ticketNumber + 1, nextTicket.get("number").asLong());

        // Номер отдаётся и в реестре тикетов
        mockMvc.perform(get("/projects/" + projectId + "/tickets").header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].number").isNotEmpty())
                .andExpect(jsonPath("$[1].number").isNotEmpty());
    }

    @Test
    void ticketNumberingIsPerProject() throws Exception {
        // Первый тикет проекта — №1, следующий — №2
        assertEquals(1, ticketNumber);
        assertEquals(2, createTicket("Второй баг").get("number").asLong());

        // В другом проекте нумерация начинается заново с №1
        String otherProjectId = createProject("Проект с отдельной нумерацией");
        mockMvc.perform(post("/projects/" + otherProjectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AddMemberDto(testerNickname + "@test.local", Set.of(ProjectRole.TESTER)))))
                .andExpect(status().isCreated());
        assertEquals(1, createTicketInProject(otherProjectId, "Первый баг другого проекта")
                .get("number").asLong());
        assertEquals(2, createTicketInProject(otherProjectId, "Второй баг другого проекта")
                .get("number").asLong());

        // И нумерация исходного проекта от этого не сдвигается
        assertEquals(3, createTicket("Третий баг исходного проекта").get("number").asLong());
    }

    @Test
    void projectCountersAreExposed() throws Exception {
        // В проекте 4 участника (тимлид + 3 добавленных) и 1 тикет
        mockMvc.perform(get("/projects/" + projectId).header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketCount").value(1))
                .andExpect(jsonPath("$.memberCount").value(4));

        createTicket("Второй баг");

        MvcResult result = mockMvc.perform(get("/projects").header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode project = findProject(objectMapper.readTree(result.getResponse().getContentAsString()));
        assertEquals(2, project.get("ticketCount").asLong());
        assertEquals(4, project.get("memberCount").asLong());
    }

    @Test
    void ticketListFiltersByStatus() throws Exception {
        // Единственный тикет в статусе «Создан»
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.CREATED.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ticketId));

        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.IN_PROGRESS.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ticketId));
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.CREATED.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.CLOSED.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void ticketListSupportsMultipleValuesPerFilter() throws Exception {
        // Второй тикет: HIGH, «В работе», ответственный dev
        JsonNode inProgress = createTicket("В работе HIGH");
        String inProgressId = inProgress.get("id").asText();
        mockMvc.perform(post("/tickets/" + inProgressId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignDeveloperDto(UUID.fromString(devMemberId)))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + inProgressId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + inProgressId + "/priority")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.HIGH))))
                .andExpect(status().isOk());

        // Третий тикет: LOW и «Закрыт» (закрывает тимлид)
        JsonNode closed = createTicket("Закрытый LOW");
        String closedId = closed.get("id").asText();
        mockMvc.perform(post("/tickets/" + closedId + "/priority")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PriorityDto(TicketPriority.LOW))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + closedId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());

        // Тикет из setup (CREATED, MEDIUM) назначаем другому разработчику
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignDeveloperDto(UUID.fromString(otherDevMemberId)))))
                .andExpect(status().isOk());

        // Несколько статусов: «Создан» + «В работе» — закрытый не попадает
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.CREATED.name(), TicketStatus.IN_PROGRESS.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.IN_PROGRESS.name(), TicketStatus.CLOSED.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Несколько приоритетов: MEDIUM + HIGH
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("priority", TicketPriority.MEDIUM.name(), TicketPriority.HIGH.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Несколько ответственных: оба разработчика
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("assignedId", devMemberId, otherDevMemberId)
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Разные фильтры объединяются по «И»: CREATED/IN_PROGRESS + HIGH = только «В работе»
        mockMvc.perform(get("/projects/" + projectId + "/tickets")
                        .param("status", TicketStatus.CREATED.name(), TicketStatus.IN_PROGRESS.name())
                        .param("priority", TicketPriority.HIGH.name())
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("В работе HIGH"));
    }

    @Test
    void developerAssignsSelfWithoutStatusChange() throws Exception {
        // Тестировщик не может назначить себя
        mockMvc.perform(post("/tickets/" + ticketId + "/assign-self")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());

        // Разработчик назначает себя: статус остаётся «Создан»
        mockMvc.perform(post("/tickets/" + ticketId + "/assign-self")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CREATED.name()))
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));

        // Повторное назначение на себя идемпотентно
        mockMvc.perform(post("/tickets/" + ticketId + "/assign-self")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigned.memberId").value(devMemberId));

        // Если ответственный уже другой — 409 с текстом сценария
        mockMvc.perform(post("/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignDeveloperDto(UUID.fromString(otherDevMemberId)))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/assign-self")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ответственный уже назначен другому разработчику"));

        // Закрытый тикет нельзя назначить на себя
        mockMvc.perform(post("/tickets/" + ticketId + "/close").header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/assign-self")
                        .header("Authorization", bearer(otherDevToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Тикет закрыт"));
    }

    @Test
    void membersExposeInProgressTicketCount() throws Exception {
        MvcResult beforeTake = mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode initialMembers = objectMapper.readTree(beforeTake.getResponse().getContentAsString());
        assertEquals(0, findMember(initialMembers, devMemberId).get("inProgressCount").asLong());

        mockMvc.perform(post("/tickets/" + ticketId + "/take").header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());

        MvcResult afterTake = mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode members = objectMapper.readTree(afterTake.getResponse().getContentAsString());
        assertEquals(1, findMember(members, devMemberId).get("inProgressCount").asLong());
        assertEquals(0, findMember(members, otherDevMemberId).get("inProgressCount").asLong());

        // «Исправлен» уже не считается «В работе»
        mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                        .header("Authorization", bearer(devToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SubmitReviewDto("release-1.0.0", List.of("https://mr.example/1")))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/projects/" + projectId + "/members").header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
        MvcResult afterSubmit = mockMvc.perform(get("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode resolvedMembers = objectMapper.readTree(afterSubmit.getResponse().getContentAsString());
        assertEquals(0, findMember(resolvedMembers, devMemberId).get("inProgressCount").asLong());
    }

    private JsonNode findProject(JsonNode projects) {
        for (JsonNode project : projects) {
            if (project.get("id").asText().equals(projectId)) {
                return project;
            }
        }
        throw new IllegalStateException("Проект не найден в списке: " + projectId);
    }

    private JsonNode findMember(JsonNode members, String memberId) {
        for (JsonNode member : members) {
            if (member.get("id").asText().equals(memberId)) {
                return member;
            }
        }
        throw new IllegalStateException("Участник не найден в списке: " + memberId);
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

    private String createProject() throws Exception {
        return createProject("Проект экранов");
    }

    private String createProject(String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectDto(title, "описание"))))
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

    private JsonNode createTicket(String title) throws Exception {
        return createTicketInProject(projectId, title);
    }

    private JsonNode createTicketInProject(String targetProjectId, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + targetProjectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto(title, "Описание бага", TicketPriority.MEDIUM))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
