package com.project3.lms.catalog.application;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.project3.lms.catalog.api.CourseDetail;
import com.project3.lms.catalog.api.CourseDetail.Viewer;
import com.project3.lms.catalog.api.CourseRequest;
import com.project3.lms.catalog.api.CourseSummary;
import com.project3.lms.catalog.api.CourseUpdateRequest;
import com.project3.lms.catalog.application.CourseNumbers.Enrollment;
import com.project3.lms.catalog.application.CourseNumbers.Numbers;
import com.project3.lms.catalog.common.ApiException;
import com.project3.lms.catalog.common.PageResponse;
import com.project3.lms.catalog.domain.Category;
import com.project3.lms.catalog.domain.Course;
import com.project3.lms.catalog.domain.CourseStatus;
import com.project3.lms.catalog.infrastructure.CategoryRepository;
import com.project3.lms.catalog.infrastructure.CourseRepository;
import com.project3.lms.catalog.infrastructure.messaging.Outbox;
import com.project3.lms.catalog.infrastructure.messaging.Topics;
import com.project3.lms.catalog.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CourseService {

    record CourseEvent(long courseId, String title, UUID trainerId) {
    }

    /** What the AI draft is based on. */
    public record DraftSource(long courseId, String title, String description, String category) {
    }

    private static final Logger audit = LoggerFactory.getLogger("AUDIT");

    private static final Map<String, Sort.Order> SORTS = Map.of(
            "title", Sort.Order.by("title").ignoreCase(),
            "category", Sort.Order.by("cat.name").ignoreCase(),
            "updatedAt", Sort.Order.by("updatedAt"),
            "createdAt", Sort.Order.by("createdAt"));

    private final CourseRepository courses;
    private final CategoryRepository categories;
    private final CourseNumbers numbers;
    private final Outbox outbox;

    CourseService(CourseRepository courses, CategoryRepository categories, CourseNumbers numbers, Outbox outbox) {
        this.courses = courses;
        this.categories = categories;
        this.numbers = numbers;
        this.outbox = outbox;
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseSummary> searchPublished(String text, String category, int page, int size, String sort) {
        return summaries(courses.searchPublished(likePattern(text), normalised(category), pageable(page, size, sort)));
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseSummary> taughtBy(CurrentUser trainer, int page, int size, String sort) {
        return summaries(courses.findByTrainer(trainer.id(), pageable(page, size, sort)));
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseSummary> all(CourseStatus status, int page, int size, String sort) {
        Set<CourseStatus> statuses = status == null ? EnumSet.allOf(CourseStatus.class) : EnumSet.of(status);
        return summaries(courses.findByStatuses(statuses, pageable(page, size, sort)));
    }

    @Transactional(readOnly = true)
    public List<String> categoryNames() {
        return categories.namesInUse();
    }

    @Transactional(readOnly = true)
    public CourseDetail detail(long courseId, CurrentUser user) {
        Course course = find(courseId);
        boolean enrolled = numbers.enrollment(courseId, user.id()).isPresent();
        if (!course.isPublished() && !canEdit(course, user) && !enrolled) {
            throw ApiException.forbidden("COURSE_NOT_PUBLISHED", "This course is not published.");
        }
        return detail(course, user);
    }

    @Transactional(readOnly = true)
    public DraftSource draftSource(long courseId, CurrentUser user) {
        Course course = find(courseId);
        if (!canEdit(course, user)) {
            throw ApiException.forbidden("NOT_COURSE_OWNER", "Only this course's trainer or an admin can change it.");
        }
        return new DraftSource(course.getId(), course.getTitle(), course.getDescription(), course.getCategoryName());
    }

    public CourseDetail create(CourseRequest request, CurrentUser trainer) {
        checkTitleFree(trainer.id(), request.title().strip(), 0);
        Course course = courses.save(new Course(trainer.id(), trainer.name(),
                request.title().strip(), request.description().strip(), category(request.category())));
        // content needs the draft before modules
        announce("CourseUpdated", course);
        return detail(course, trainer);
    }

    public CourseDetail update(long courseId, CourseUpdateRequest request, CurrentUser user) {
        return change(courseId, user, course -> {
            String title = request.title() == null ? course.getTitle() : request.title().strip();
            checkTitleFree(course.getTrainerId(), title, courseId);
            course.edit(title,
                    request.description() == null ? course.getDescription() : request.description().strip(),
                    request.category() == null ? course.getCategory() : category(request.category()));
            announce("CourseUpdated", course);
        });
    }

    private void checkTitleFree(UUID trainerId, String title, long courseId) {
        if (courses.titleTaken(trainerId, title, courseId)) {
            throw ApiException.conflict("DUPLICATE_TITLE", "This trainer already has a course called \"" + title + "\".");
        }
    }

    public CourseDetail publish(long courseId, CurrentUser user) {
        return change(courseId, user, course -> {
            course.publish();
            announce("CoursePublished", course);
            audit.info("COURSE_PUBLISHED courseId={} by={}", courseId, user.id());
        });
    }

    public CourseDetail archive(long courseId, CurrentUser user) {
        return change(courseId, user, course -> {
            course.archive();
            announce("CourseArchived", course);
            audit.info("COURSE_ARCHIVED courseId={} by={}", courseId, user.id());
        });
    }

    private CourseDetail change(long courseId, CurrentUser user, Consumer<Course> change) {
        Course course = find(courseId);
        if (!canEdit(course, user)) {
            throw ApiException.forbidden("NOT_COURSE_OWNER", "Only this course's trainer or an admin can change it.");
        }
        change.accept(course);
        courses.flush();
        return detail(course, user);
    }

    private void announce(String type, Course course) {
        outbox.append(UUID.randomUUID(), Topics.COURSE_EVENTS, String.valueOf(course.getId()), type,
                new CourseEvent(course.getId(), course.getTitle(), course.getTrainerId()));
    }

    private Course find(long courseId) {
        return courses.findById(courseId).orElseThrow(() -> notFound(courseId));
    }

    private static ApiException notFound(long courseId) {
        return ApiException.notFound("COURSE_NOT_FOUND", "There is no course " + courseId + ".");
    }

    private static boolean canEdit(Course course, CurrentUser user) {
        return user.isAdmin() || course.getTrainerId().equals(user.id());
    }

    private CourseDetail detail(Course course, CurrentUser user) {
        Enrollment enrollment = numbers.enrollment(course.getId(), user.id()).orElse(null);
        boolean canEnroll = user.isLearner() && course.isPublished() && enrollment == null;
        return CourseDetail.of(course, numbers.of(List.of(course.getId())).get(course.getId()),
                Viewer.of(user.loggedIn(), canEdit(course, user), canEnroll, enrollment));
    }

    private PageResponse<CourseSummary> summaries(Page<Course> page) {
        Map<Long, Numbers> found = numbers.of(page.map(Course::getId).getContent());
        return PageResponse.of(page, page.map(c -> CourseSummary.of(c, found.get(c.getId()))).getContent());
    }

    private Category category(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        categories.addIfMissing(name.strip());
        return categories.findByNameIgnoreCase(name.strip());
    }

    private static Pageable pageable(int page, int size, String sort) {
        String[] parts = (sort.isBlank() ? "title" : sort).split(",");
        Sort.Order order = SORTS.get(parts[0]);
        if (order == null) {
            throw ApiException.badRequest("INVALID_SORT", "Sort by title, category, createdAt or updatedAt.");
        }
        boolean descending = parts.length > 1 && parts[1].equalsIgnoreCase("desc");
        // no category sorts last
        Sort.Order chosen = descending ? order.with(Sort.Direction.DESC).nullsFirst() : order.with(Sort.Direction.ASC).nullsLast();
        return PageRequest.of(page, size, Sort.by(chosen, Sort.Order.by("id")));
    }

    /** Escapes LIKE wildcards. */
    private static String likePattern(String text) {
        String escaped = normalised(text).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }

    private static String normalised(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
