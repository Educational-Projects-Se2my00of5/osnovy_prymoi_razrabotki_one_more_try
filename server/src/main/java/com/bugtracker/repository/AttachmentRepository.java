package com.bugtracker.repository;

import com.bugtracker.domain.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {

    List<Attachment> findByTicket_IdOrderByCreatedAtAsc(UUID ticketId);

    List<Attachment> findByTicket_IdIn(Collection<UUID> ticketIds);
}
