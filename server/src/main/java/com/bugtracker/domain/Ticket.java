package com.bugtracker.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Баг-тикет. Автор — участник проекта с ролью TESTER, назначенный разработчик —
 * участник с ролью DEVELOPER (может быть пустым). Переходы жизненного цикла
 * выполняет lifecycle-сервис (промт 04); методы reassignDeveloper/createFixRecord
 * с диаграммы классов живут там.
 */
@Entity
@Table(name = "ticket",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_ticket_project_number", columnNames = {"project_id", "number"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Ticket {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Номер тикета внутри проекта для отображения «#N» (с 1 по порядку создания). */
    @Column(nullable = false)
    private Long number;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "text", nullable = false)
    private String description;

    /** Дедлайн, назначается тимлидом; может быть пустым. */
    @Column
    private LocalDateTime deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TicketPriority priority;

    /** Автор тикета: участник проекта с ролью TESTER. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private ProjectMember author;

    /** Назначенный разработчик: участник проекта с ролью DEVELOPER; может быть пустым. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_id")
    private ProjectMember assigned;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Заполняется при достижении статуса CLOSED. */
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
}
