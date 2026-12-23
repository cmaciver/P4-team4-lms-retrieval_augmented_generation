package com.syskan.lms.content.application;

import com.syskan.lms.content.api.ContentDtos.CourseOutlineResponse;
import com.syskan.lms.content.api.ContentDtos.LessonRequest;
import com.syskan.lms.content.api.ContentDtos.LessonResponse;
import com.syskan.lms.content.api.ContentDtos.LessonTextResponse;
import com.syskan.lms.content.api.ContentDtos.ModuleRequest;
import com.syskan.lms.content.api.ContentDtos.ModuleResponse;
import com.syskan.lms.content.common.ApiException;
import com.syskan.lms.content.domain.CourseModule;
import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.Lesson;
import com.syskan.lms.content.infrastructure.persistence.CourseModuleRepository;
import com.syskan.lms.content.infrastructure.persistence.LessonRepository;
import com.syskan.lms.content.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ordered modules and lessons (ported from P2's ContentService). Anyone can see a visible course's
 * outline; the lesson content itself (URL / text) is only returned to enrolled learners, the
 * course's trainer and admins.
 */
@Service
@Transactional
public class ContentService {

    private final CourseModuleRepository modules;
    private final LessonRepository lessons;
    private final CourseAccess access;
    private final Clock clock;
    private final int aiTextMaxChars;

    public ContentService(CourseModuleRepository modules, LessonRepository lessons, CourseAccess access,
            Clock clock, @Value("${app.content.ai-text-max-chars:8000}") int aiTextMaxChars) {
        this.modules = modules;
        this.lessons = lessons;
        this.access = access;
        this.clock = clock;
        this.aiTextMaxChars = aiTextMaxChars;
    }

    @Transactional(readOnly = true)
    public CourseOutlineResponse outline(Long courseId, CurrentUser user) {
        CourseRef course = access.visible(courseId, user);
        boolean manage = access.canManage(course, user);
        boolean enrolled = access.isEnrolled(user, courseId);
        boolean unlocked = manage || enrolled;
        Map<Long, List<Lesson>> lessonsByModule = lessons.findByCourseId(courseId).stream()
                .collect(Collectors.groupingBy(l -> l.getModule().getId()));
        List<ModuleResponse> outline = modules.findByCourseIdOrderByPositionAsc(courseId).stream()
                .map(m -> toModule(m, lessonsByModule.getOrDefault(m.getId(), List.of()), unlocked))
                .toList();
        return new CourseOutlineResponse(courseId, course.getTitle(), manage, enrolled, outline);
    }

    @Transactional(readOnly = true)
    public LessonResponse getLesson(Long lessonId, CurrentUser user) {
        Lesson lesson = findLesson(lessonId);
        CourseRef course = access.visible(lesson.courseId(), user);
        if (!access.canManage(course, user) && !access.isEnrolled(user, course.getCourseId())) {
            throw ApiException.forbidden("NOT_ENROLLED", "Enroll in this course to open its lessons.");
        }
        return toLesson(lesson, true);
    }

    /**
     * The lesson's text, for AI quiz drafting (called by enrollment-assessment-service with the
     * trainer's own login token, so the usual "course's trainer or admin" rule applies).
     * Uses the lesson's body text, or its description when it has none (e.g. a video lesson),
     * cut to the AI input limit.
     */
    @Transactional(readOnly = true)
    public LessonTextResponse lessonText(Long lessonId, CurrentUser user) {
        Lesson lesson = findLesson(lessonId);
        access.managed(lesson.courseId(), user);
        String text = hasText(lesson.getBodyText()) ? lesson.getBodyText().strip()
                : hasText(lesson.getDescription()) ? lesson.getDescription().strip() : null;
        if (text == null) {
            throw ApiException.unprocessable("NO_LESSON_TEXT",
                    "This lesson has no text or description to draft questions from.");
        }
        String limited = limit(text, aiTextMaxChars);
        return new LessonTextResponse(lesson.getId(), lesson.courseId(), lesson.getTitle(), lesson.getType(),
                limited, limited.length(), limited.length() < text.length());
    }

    public ModuleResponse createModule(Long courseId, ModuleRequest request, CurrentUser user) {
        access.managed(courseId, user);
        CourseModule module = CourseModule.create(courseId, modules.maxPosition(courseId) + 1,
                request.title().trim(), request.description(), user.id(), clock.instant());
        return toModule(modules.save(module), List.of(), true);
    }

    public ModuleResponse updateModule(Long moduleId, ModuleRequest request, CurrentUser user) {
        CourseModule module = managedModule(moduleId, user);
        module.edit(request.title().trim(), request.description(), clock.instant());
        return toModule(module, lessons.findByModuleIdOrderByPositionAsc(moduleId), true);
    }

    /** Deletes the module; the database also deletes its lessons and their progress. */
    public void deleteModule(Long moduleId, CurrentUser user) {
        modules.delete(managedModule(moduleId, user));
    }

    public List<ModuleResponse> reorderModules(Long courseId, List<Long> ids, CurrentUser user) {
        access.managed(courseId, user);
        Map<Long, CourseModule> byId = requireSameIds(modules.findByCourseIdOrderByPositionAsc(courseId),
                CourseModule::getId, ids, "module");
        Instant now = clock.instant();
        // Positions are unique per course: park everything on negative numbers first, then write the
        // final order, so no two rows ever hold the same position in between.
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).moveTo(-(i + 1), now);
        }
        modules.flush();
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).moveTo(i + 1, now);
        }
        Map<Long, List<Lesson>> lessonsByModule = lessons.findByCourseId(courseId).stream()
                .collect(Collectors.groupingBy(l -> l.getModule().getId()));
        return ids.stream()
                .map(id -> toModule(byId.get(id), lessonsByModule.getOrDefault(id, List.of()), true))
                .toList();
    }

    public LessonResponse createLesson(Long moduleId, LessonRequest request, CurrentUser user) {
        CourseModule module = managedModule(moduleId, user);
        Lesson lesson = Lesson.create(module, lessons.maxPosition(moduleId) + 1, details(request), user.id(),
                clock.instant());
        return toLesson(lessons.save(lesson), true);
    }

    public LessonResponse updateLesson(Long lessonId, LessonRequest request, CurrentUser user) {
        Lesson lesson = findLesson(lessonId);
        access.managed(lesson.courseId(), user);
        lesson.edit(details(request), clock.instant());
        return toLesson(lesson, true);
    }

    /** Deletes the lesson; the database also deletes learners' progress on it. */
    public void deleteLesson(Long lessonId, CurrentUser user) {
        Lesson lesson = findLesson(lessonId);
        access.managed(lesson.courseId(), user);
        lessons.delete(lesson);
    }

    public List<LessonResponse> reorderLessons(Long moduleId, List<Long> ids, CurrentUser user) {
        managedModule(moduleId, user);
        Map<Long, Lesson> byId = requireSameIds(lessons.findByModuleIdOrderByPositionAsc(moduleId), Lesson::getId,
                ids, "lesson");
        Instant now = clock.instant();
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).moveTo(-(i + 1), now);
        }
        lessons.flush();
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).moveTo(i + 1, now);
        }
        return ids.stream().map(id -> toLesson(byId.get(id), true)).toList();
    }

    // ---- used by ProgressService --------------------------------------------------------------

    @Transactional(readOnly = true)
    public Lesson findLesson(Long lessonId) {
        return lessons.findWithModule(lessonId).orElseThrow(
                () -> ApiException.notFound("LESSON_NOT_FOUND", "There is no lesson " + lessonId + "."));
    }

    @Transactional(readOnly = true)
    public List<Lesson> lessonsOfCourse(Long courseId) {
        return lessons.findByCourseId(courseId);
    }

    // ---- helpers ------------------------------------------------------------------------------

    private CourseModule managedModule(Long moduleId, CurrentUser user) {
        CourseModule module = modules.findById(moduleId).orElseThrow(
                () -> ApiException.notFound("MODULE_NOT_FOUND", "There is no module " + moduleId + "."));
        access.managed(module.getCourseId(), user);
        return module;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** Cuts to at most max characters without splitting an emoji or other two-part character. */
    static String limit(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max;
        return text.substring(0, end);
    }

    static <T> Map<Long, T> requireSameIds(List<T> items, ToLongFunction<T> idOf, List<Long> ids, String what) {
        Map<Long, T> byId = items.stream().collect(Collectors.toMap(idOf::applyAsLong, Function.identity()));
        if (ids.size() != byId.size() || !byId.keySet().equals(new HashSet<>(ids))) {
            throw ApiException.badRequest("INVALID_ORDER", "Send every " + what + " id exactly once.");
        }
        return byId;
    }

    /** Same rules as P2: TEXT lessons need text, every other type needs a URL. */
    static Lesson.Details details(LessonRequest request) {
        boolean needsUrl = request.type().needsUrl();
        if (needsUrl && (request.resourceUrl() == null || request.resourceUrl().isBlank())) {
            throw ApiException.badRequest("INVALID_LESSON", request.type() + " lessons need a resource URL.");
        }
        if (!needsUrl && (request.contentText() == null || request.contentText().isBlank())) {
            throw ApiException.badRequest("INVALID_LESSON", "TEXT lessons need content text.");
        }
        return new Lesson.Details(
                request.title().trim(),
                request.description(),
                request.type(),
                needsUrl ? request.resourceUrl().trim() : null,
                needsUrl ? request.contentText() : request.contentText().trim(),
                request.durationMinutes(),
                request.required() == null || request.required());
    }

    private static ModuleResponse toModule(CourseModule m, List<Lesson> moduleLessons, boolean unlocked) {
        return new ModuleResponse(m.getId(), m.getCourseId(), m.getTitle(), m.getDescription(), m.getPosition(),
                moduleLessons.stream().map(l -> toLesson(l, unlocked)).toList());
    }

    static LessonResponse toLesson(Lesson l, boolean unlocked) {
        return new LessonResponse(l.getId(), l.getModule().getId(), l.courseId(), l.getTitle(), l.getDescription(),
                l.getType(), unlocked ? l.getResourceUrl() : null, unlocked ? l.getBodyText() : null,
                l.getDurationMinutes(), l.getPosition(), l.isRequired(), !unlocked);
    }
}
