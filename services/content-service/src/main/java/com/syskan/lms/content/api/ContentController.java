package com.syskan.lms.content.api;

import com.syskan.lms.content.api.ContentDtos.CourseOutlineResponse;
import com.syskan.lms.content.api.ContentDtos.CourseProgressResponse;
import com.syskan.lms.content.api.ContentDtos.LessonRequest;
import com.syskan.lms.content.api.ContentDtos.LessonResponse;
import com.syskan.lms.content.api.ContentDtos.LessonTextResponse;
import com.syskan.lms.content.api.ContentDtos.ModuleRequest;
import com.syskan.lms.content.api.ContentDtos.ModuleResponse;
import com.syskan.lms.content.api.ContentDtos.ProgressRequest;
import com.syskan.lms.content.api.ContentDtos.ReorderRequest;
import com.syskan.lms.content.application.ContentService;
import com.syskan.lms.content.application.ProgressService;
import com.syskan.lms.content.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The 12 P2 content endpoints (same paths and bodies, so the frontend keeps working), plus the
 * lesson-text endpoint enrollment-assessment-service uses for AI quiz drafting.
 */
@Tag(name = "M3 Content & Progress")
@RestController
@RequestMapping("/api/v1")
class ContentController {

    private static final String TRAINER_OR_ADMIN = "hasAnyRole('TRAINER', 'ADMIN')";

    private final ContentService content;
    private final ProgressService progress;

    ContentController(ContentService content, ProgressService progress) {
        this.content = content;
        this.progress = progress;
    }

    @Operation(summary = "Course outline: ordered modules and lessons (content locked until enrolled)")
    @GetMapping({"/courses/{courseId}/modules", "/courses/{courseId}/content"})
    CourseOutlineResponse outline(@PathVariable Long courseId, @AuthenticationPrincipal Jwt jwt) {
        return content.outline(courseId, CurrentUser.from(jwt));
    }

    @Operation(summary = "Add a module at the end of a course (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @PostMapping("/courses/{courseId}/modules")
    @ResponseStatus(HttpStatus.CREATED)
    ModuleResponse createModule(@PathVariable Long courseId, @Valid @RequestBody ModuleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.createModule(courseId, request, CurrentUser.from(jwt));
    }

    @Operation(summary = "Reorder a course's modules (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @RequestMapping(method = {RequestMethod.PUT, RequestMethod.PATCH},
            path = {"/courses/{courseId}/modules/order", "/courses/{courseId}/modules/reorder"})
    List<ModuleResponse> reorderModules(@PathVariable Long courseId, @Valid @RequestBody ReorderRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.reorderModules(courseId, request.ids(), CurrentUser.from(jwt));
    }

    @Operation(summary = "Update a module (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @PutMapping("/modules/{moduleId}")
    ModuleResponse updateModule(@PathVariable Long moduleId, @Valid @RequestBody ModuleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.updateModule(moduleId, request, CurrentUser.from(jwt));
    }

    @Operation(summary = "Delete a module and its lessons (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @DeleteMapping("/modules/{moduleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteModule(@PathVariable Long moduleId, @AuthenticationPrincipal Jwt jwt) {
        content.deleteModule(moduleId, CurrentUser.from(jwt));
    }

    @Operation(summary = "Add a lesson at the end of a module (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @PostMapping("/modules/{moduleId}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    LessonResponse createLesson(@PathVariable Long moduleId, @Valid @RequestBody LessonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.createLesson(moduleId, request, CurrentUser.from(jwt));
    }

    @Operation(summary = "Reorder a module's lessons (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @RequestMapping(method = {RequestMethod.PUT, RequestMethod.PATCH},
            path = {"/modules/{moduleId}/lessons/order", "/modules/{moduleId}/lessons/reorder"})
    List<LessonResponse> reorderLessons(@PathVariable Long moduleId, @Valid @RequestBody ReorderRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.reorderLessons(moduleId, request.ids(), CurrentUser.from(jwt));
    }

    @Operation(summary = "Open a lesson (enrolled learner / owner / ADMIN)")
    @GetMapping("/lessons/{lessonId}")
    LessonResponse lesson(@PathVariable Long lessonId, @AuthenticationPrincipal Jwt jwt) {
        return content.getLesson(lessonId, CurrentUser.from(jwt));
    }

    @Operation(summary = "A lesson's text for AI quiz drafting, max 8,000 characters (owner/ADMIN; "
            + "called by enrollment-assessment-service with the trainer's token)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @GetMapping("/lessons/{lessonId}/text")
    LessonTextResponse lessonText(@PathVariable Long lessonId, @AuthenticationPrincipal Jwt jwt) {
        return content.lessonText(lessonId, CurrentUser.from(jwt));
    }

    @Operation(summary = "Update a lesson (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @PutMapping("/lessons/{lessonId}")
    LessonResponse updateLesson(@PathVariable Long lessonId, @Valid @RequestBody LessonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return content.updateLesson(lessonId, request, CurrentUser.from(jwt));
    }

    @Operation(summary = "Delete a lesson (owner/ADMIN)")
    @PreAuthorize(TRAINER_OR_ADMIN)
    @DeleteMapping("/lessons/{lessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteLesson(@PathVariable Long lessonId, @AuthenticationPrincipal Jwt jwt) {
        content.deleteLesson(lessonId, CurrentUser.from(jwt));
    }

    @Operation(summary = "Record my progress on a lesson; returns my course progress")
    @RequestMapping(method = {RequestMethod.PUT, RequestMethod.POST}, path = "/lessons/{lessonId}/progress")
    CourseProgressResponse updateProgress(@PathVariable Long lessonId, @Valid @RequestBody ProgressRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return progress.update(lessonId, request.status(), CurrentUser.from(jwt));
    }

    @Operation(summary = "My progress in a course")
    @GetMapping("/courses/{courseId}/progress")
    CourseProgressResponse myProgress(@PathVariable Long courseId, @AuthenticationPrincipal Jwt jwt) {
        return progress.forCourse(courseId, CurrentUser.from(jwt));
    }
}
