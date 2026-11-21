package com.bugtracker.api;

import com.bugtracker.api.dto.AddMemberDto;
import com.bugtracker.api.dto.CreateProjectDto;
import com.bugtracker.api.dto.CreateTicketDto;
import com.bugtracker.api.dto.LoginDto;
import com.bugtracker.api.dto.RegisterDto;
import com.bugtracker.api.dto.SubmitReviewDto;
import com.bugtracker.api.dto.TesterCommentDto;
import com.bugtracker.domain.ProjectRole;
import com.bugtracker.domain.TicketPriority;
import com.bugtracker.domain.TicketStatus;
import com.bugtracker.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Закрытие тикета тимлидом (промт 08, отдельный тест): по автомату состояний
 * «Активный тикет → Закрыт» доступно из любого активного статуса — «Создан»,
 * «В работе», «Исправлен», «Возвращён». FixRecord при этом может отсутствовать.
 */
class TeamLeadCloseIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String leadToken;
    private String testerToken;
    private String devToken;
    private String otherTesterToken;
    private String outsiderToken;
    private String projectId;

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String testerNickname = "tester" + suffix;
        String devNickname = "dev" + suffix;
        leadToken = register("lead" + suffix);
        testerToken = register(testerNickname);
        devToken = register(devNickname);
        otherTesterToken = register("tester2" + suffix);
        outsiderToken = register("ghost" + suffix);

        projectId = createProject();
        addMember(testerNickname, ProjectRole.TESTER);
        addMember(devNickname, ProjectRole.DEVELOPER);
        addMember("tester2" + suffix, ProjectRole.TESTER);
    }

    @ParameterizedTest(name = "тимлид закрывает тикет из статуса {0}")
    @EnumSource(value = TicketStatus.class, names = {"CREATED", "IN_PROGRESS", "RESOLVED", "REOPENED"})
    void teamLeadClosesFromAnyActiveStatus(TicketStatus activeStatus) throws Exception {
        String ticketId = prepareTicket(activeStatus);

        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        // «Закрыт» — финальное состояние: повторное закрытие и взятие в работу запрещены
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isConflict());

        // История исправлений читается после закрытия (для RESOLVED/REOPENED — одна запись)
        mockMvc.perform(get("/tickets/" + ticketId + "/fix-records")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk());
    }

    @Test
    void nonLeadCannotCloseActiveTicket() throws Exception {
        String ticketId = prepareTicket(TicketStatus.CREATED);

        // Тестировщик (даже автор), разработчик и не-участник закрыть не могут
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(outsiderToken)))
                .andExpect(status().isForbidden());

        // В «В работе» права те же: тимлид закрывает, остальные — нет
        mockMvc.perform(post("/tickets/" + ticketId + "/take")
                        .header("Authorization", bearer(devToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/tickets/" + ticketId + "/close")
                        .header("Authorization", bearer(leadToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()));
    }

    @Test
    void authorTesterCannotCloseBeforeReview() throws Exception {
        // Автор закрывает только из «Исправлен»; из «Создан» и «Возвращён» — 403
        String createdTicketId = prepareTicket(TicketStatus.CREATED);
        mockMvc.perform(post("/tickets/" + createdTicketId + "/close")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TesterCommentDto("Закрываю заранее"))))
                .andExpect(status().isForbidden());

        String reopenedTicketId = prepareTicket(TicketStatus.REOPENED);
        mockMvc.perform(post("/tickets/" + reopenedTicketId + "/close")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isForbidden());

        // А из «Исправлен» автор закрывает штатно
        String resolvedTicketId = prepareTicket(TicketStatus.RESOLVED);
        mockMvc.perform(post("/tickets/" + resolvedTicketId + "/close")
                        .header("Authorization", bearer(testerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(TicketStatus.CLOSED.name()));
    }

    /** Создаёт тикет и переводит его в заданный активный статус. */
    private String prepareTicket(TicketStatus targetStatus) throws Exception {
        String ticketId = createTicket();
        switch (targetStatus) {
            case CREATED -> {
                // тикет уже создан
            }
            case IN_PROGRESS -> mockMvc.perform(post("/tickets/" + ticketId + "/take")
                            .header("Authorization", bearer(devToken)))
                    .andExpect(status().isOk());
            case RESOLVED -> {
                mockMvc.perform(post("/tickets/" + ticketId + "/take")
                                .header("Authorization", bearer(devToken)))
                        .andExpect(status().isOk());
                mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                                .header("Authorization", bearer(devToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                        new SubmitReviewDto("v1.0.0", List.of("https://mr.example/1")))))
                        .andExpect(status().isOk());
            }
            case REOPENED -> {
                mockMvc.perform(post("/tickets/" + ticketId + "/take")
                                .header("Authorization", bearer(devToken)))
                        .andExpect(status().isOk());
                mockMvc.perform(post("/tickets/" + ticketId + "/submit-review")
                                .header("Authorization", bearer(devToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(
                                        new SubmitReviewDto("v1.0.0", List.of("https://mr.example/1")))))
                        .andExpect(status().isOk());
                mockMvc.perform(post("/tickets/" + ticketId + "/reopen")
                                .header("Authorization", bearer(testerToken)))
                        .andExpect(status().isOk());
            }
            default -> throw new IllegalArgumentException("Статус не является активным: " + targetStatus);
        }
        return ticketId;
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
        MvcResult result = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateProjectDto("Проект закрытия тимлидом", "Проверка автомата"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private void addMember(String nickname, ProjectRole role) throws Exception {
        mockMvc.perform(post("/projects/" + projectId + "/members")
                        .header("Authorization", bearer(leadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddMemberDto(nickname + "@test.local", Set.of(role)))))
                .andExpect(status().isCreated());
    }

    private String createTicket() throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/tickets")
                        .header("Authorization", bearer(testerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateTicketDto("Тикет для закрытия", "Описание", TicketPriority.MEDIUM))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
