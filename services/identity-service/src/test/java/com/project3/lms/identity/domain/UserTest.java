package com.project3.lms.identity.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void timestampsAreSetOnSave() {
        User user = new User();

        user.onCreate();
        assertThat(user.getCreatedAt()).isNotNull().isEqualTo(user.getUpdatedAt());

        user.onUpdate();
        assertThat(user.getUpdatedAt()).isAfterOrEqualTo(user.getCreatedAt());
    }
}
