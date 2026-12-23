package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.UserProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserProjectionRepository extends JpaRepository<UserProjection, String> {

    @Query("select count(distinct u) from UserProjection u join u.roles r where r = :role")
    long countByRole(@Param("role") String role);

    @Query("select distinct u.userId from UserProjection u join u.roles r where r = :role")
    List<String> findUserIdsByRole(@Param("role") String role);
}
