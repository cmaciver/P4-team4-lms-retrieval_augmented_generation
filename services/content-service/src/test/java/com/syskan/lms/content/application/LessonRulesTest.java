package com.syskan.lms.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.syskan.lms.content.api.ContentDtos.LessonRequest;
import com.syskan.lms.content.common.ApiException;
import com.syskan.lms.content.domain.Lesson;
import com.syskan.lms.content.domain.LessonType;
import org.junit.jupiter.api.Test;

/** The lesson rules on their own (the HTTP checks already stop some of these inputs earlier). */
class LessonRulesTest {

    @Test
    void urlLessonsNeedANonBlankUrl() {
        LessonRequest blankUrl = new LessonRequest("t", null, LessonType.LINK, "  ", null, null, null);

        assertThatThrownBy(() -> ContentService.details(blankUrl))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("LINK lessons need a resource URL");
    }

    @Test
    void textLessonDropsAnyUrlAndDefaultsToRequired() {
        LessonRequest text = new LessonRequest(" Title ", "d", LessonType.TEXT, "https://ignored.test", " Body ",
                5, null);

        Lesson.Details details = ContentService.details(text);

        assertThat(details.title()).isEqualTo("Title");
        assertThat(details.resourceUrl()).isNull();
        assertThat(details.bodyText()).isEqualTo("Body");
        assertThat(details.required()).isTrue();
    }

    @Test
    void limitKeepsShortTextAndNeverSplitsATwoPartCharacter() {
        assertThat(ContentService.limit("short", 10)).isEqualTo("short");
        assertThat(ContentService.limit("abcdef", 4)).isEqualTo("abcd");
        assertThat(ContentService.limit("abc\uD83D\uDE00", 4)).isEqualTo("abc");
    }
}
