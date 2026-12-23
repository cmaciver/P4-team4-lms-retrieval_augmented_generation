package com.project3.lms.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "course_projection")
public class CourseProjection {

    @Id
    @Column(name = "course_id", length = 64)
    private String courseId;

    @Column(length = 200)
    private String title;

    @Column(name = "trainer_id", length = 64)
    private String trainerId;

    @Column(nullable = false, length = 20)
    private String status;   // PUBLISHED | ARCHIVED
}
