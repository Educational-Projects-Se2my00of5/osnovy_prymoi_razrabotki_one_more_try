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
 * One "submit for review" cycle of a ticket: release, commit/MR links and the tester's verdict.
 * A ticket accumulates one record per review round.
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

    /** Developer who submitted the fix (assigned member at submit time). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private ProjectMember author;

    /**
     * Tester who reviewed the fix; set on reopen/close together with the verdict.
     * Nullable while the record is PENDING (per the lifecycle in docs/diagrams/03 and 04).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tester_id")
    private ProjectMember tester;

    /** Release in which the fix shipped; required at submit time. */
    @Column(nullable = false)
    private String release;

    /** Links to commits/MRs; required at submit time. */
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

    /** Reviewer's comment; optional both on reopen and on close (team decision #1). */
    @Column(name = "tester_comment", columnDefinition = "text")
    private String testerComment;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** When the tester reviewed the fix (on reopen/close); null while PENDING. */
    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;
}
