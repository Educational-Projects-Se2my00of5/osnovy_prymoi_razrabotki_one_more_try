package com.bugtracker.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Один цикл «передача на проверку» тикета: релиз, ссылки на коммиты/MR,
 * комментарий разработчика и вердикт тестировщика. Тикет накапливает по одной
 * записи на каждый цикл проверки.
 */
@Entity
@Table(name = "fix_record")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FixRecord {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    /** Разработчик, передавший исправление на проверку. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private ProjectMember author;

    /**
     * Тестировщик, проверивший исправление; заполняется при возврате/закрытии
     * вместе с вердиктом. Nullable, пока запись в статусе PENDING
     * (по жизненному циклу в docs/diagrams/03 и 04).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tester_id")
    private ProjectMember tester;

    /** Релиз, в котором вышло исправление; необязателен и не длиннее 15 символов (решения №17, №18). */
    @Column
    private String release;

    /** Ссылки на коммиты/MR; необязательны (решение №17). */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "fix_record_commit_links",
            joinColumns = @JoinColumn(name = "fix_record_id"))
    @Column(name = "commit_link", columnDefinition = "text", nullable = false)
    @OrderColumn(name = "sort_order")
    @Builder.Default
    private List<String> commitLinks = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FixVerdict verdict;

    /** Комментарий разработчика к исправлению; необязателен (решение №17). */
    @Column(name = "developer_comment", columnDefinition = "text")
    private String developerComment;

    /** Комментарий проверяющего; необязателен и при возврате, и при закрытии (решение №1). */
    @Column(name = "tester_comment", columnDefinition = "text")
    private String testerComment;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Когда тестировщик проверил исправление (при возврате/закрытии); null, пока PENDING. */
    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;
}
