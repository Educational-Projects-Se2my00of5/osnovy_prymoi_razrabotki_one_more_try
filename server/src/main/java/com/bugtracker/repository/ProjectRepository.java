package com.bugtracker.repository;

import com.bugtracker.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    /** Проекты, участником которых является пользователь (список проектов, сценарий 1). */
    @Query("""
            select p from Project p
            where p.id in (select m.project.id from ProjectMember m where m.user.id = :userId)
            order by p.createdAt asc
            """)
    List<Project> findAllByMemberUserId(@Param("userId") UUID userId);

    /** Есть ли проект с таким названием (без учёта регистра). */
    boolean existsByTitleIgnoreCase(String title);

    /** Есть ли другой проект с таким названием (при редактировании текущий не учитывается). */
    boolean existsByTitleIgnoreCaseAndIdNot(String title, UUID id);
}
