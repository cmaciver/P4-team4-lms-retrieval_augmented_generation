package com.project3.lms.catalog.application;

import com.project3.lms.catalog.api.DescriptionDraft;
import com.project3.lms.catalog.application.CourseService.DraftSource;
import com.project3.lms.catalog.infrastructure.ai.AiWriter;
import com.project3.lms.catalog.security.CurrentUser;
import org.springframework.stereotype.Service;

/** Drafts go back unsaved. */
@Service
public class DescriptionDrafts {

    static final int MAX_LENGTH = 2000;

    private static final String INSTRUCTIONS = """
            You write course descriptions for a corporate learning catalogue.
            Write two short paragraphs in plain English for the learners who might take the course.
            Say what they will learn and who it is for. Reply with the description only.""";

    private final CourseService courses;
    private final AiWriter writer;

    DescriptionDrafts(CourseService courses, AiWriter writer) {
        this.courses = courses;
        this.writer = writer;
    }

    public DescriptionDraft draft(long courseId, String notes, CurrentUser user) {
        DraftSource course = courses.draftSource(courseId, user);
        String text = writer.write(INSTRUCTIONS, ask(course, notes)).strip();
        if (text.length() > MAX_LENGTH) {
            text = text.substring(0, MAX_LENGTH);
        }
        return new DescriptionDraft(courseId, text);
    }

    private static String ask(DraftSource course, String notes) {
        return """
                Title: %s
                Category: %s
                Current description: %s
                Trainer notes: %s""".formatted(course.title(), orNone(course.category()), course.description(), orNone(notes));
    }

    private static String orNone(String value) {
        return value == null || value.isBlank() ? "none" : value.strip();
    }
}
