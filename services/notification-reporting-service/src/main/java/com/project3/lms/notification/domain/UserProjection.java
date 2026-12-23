package com.project3.lms.notification.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/** Local copy of who exists and what roles they hold, built from identity events. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "user_projection")
public class UserProjection {

    @Id
    @Column(name = "user_id", length = 64)
    private String userId;

    @Column(name = "full_name", length = 150)
    private String fullName;

    @Column(nullable = false, length = 20)
    private String status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_projection_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role_name", length = 20)
    private Set<String> roles = new HashSet<>();
}
