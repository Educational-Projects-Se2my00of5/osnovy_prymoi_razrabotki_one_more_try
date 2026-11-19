package com.bugtracker.repository;

import com.bugtracker.domain.ProjectMember;
import com.bugtracker.domain.ProjectRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    List<ProjectMember> findByProject_Id(UUID projectId);

    Optional<ProjectMember> findByProject_IdAndUser_Id(UUID projectId, UUID userId);

    boolean existsByProject_IdAndUser_Id(UUID projectId, UUID userId);

    long countByProject_Id(UUID projectId);

    /** Число участников по проектам — счётчики карточек списка проектов одним запросом. */
    @Query("select m.project.id as projectId, count(m) as total from ProjectMember m group by m.project.id")
    List<ProjectMemberCount> countMembersByProject();

    /** Число участников проекта с данной ролью (join по коллекции ролей). */
    @Query("select count(m) from ProjectMember m join m.roles r where m.project.id = :projectId and r = :role")
    long countByProjectIdAndRole(@Param("projectId") UUID projectId, @Param("role") ProjectRole role);

    /**
     * Есть ли у пользователя проекта данная роль. Проверка без загрузки сущности
     * участника — при удалении проекта managed ProjectMember со ссылкой на
     * удаляемый проект приводит к TransientPropertyValueException на flush.
     */
    @Query("""
            select count(m) > 0
            from ProjectMember m
            join m.roles r
            where m.project.id = :projectId and m.user.id = :userId and r = :role
            """)
    boolean hasProjectRole(@Param("projectId") UUID projectId,
                           @Param("userId") UUID userId,
                           @Param("role") ProjectRole role);

    interface ProjectMemberCount {
        UUID getProjectId();

        long getTotal();
    }
}
