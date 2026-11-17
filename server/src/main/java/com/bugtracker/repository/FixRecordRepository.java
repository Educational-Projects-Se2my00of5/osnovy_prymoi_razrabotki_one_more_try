package com.bugtracker.repository;

import com.bugtracker.domain.FixRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FixRecordRepository extends JpaRepository<FixRecord, UUID> {
}
