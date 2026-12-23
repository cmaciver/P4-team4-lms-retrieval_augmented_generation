package com.project3.lms.infrastructure.persistence;

import com.project3.lms.domain.UserRef;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserRefRepository extends JpaRepository<UserRef, UUID> {
}
