/*
 * API TYPES — the exact JSON shapes the Spring Boot API sends and receives.
 * One section per module. Ids are numbers (Java Long).
 */

export type Role = "ADMIN" | "TRAINER" | "LEARNER";

export interface ApiErrorBody {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  fieldErrors?: { field: string; message: string }[] | null;
  traceId: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---------- M1 Identity ----------
export interface LoginResponse {
  accessToken: string;
  refreshToken?: string;
  tokenType: "Bearer";
  expiresIn: number;
  user: { userId: string; email: string; roles: Role[] };
}

export interface UserProfile {
  userId: string;
  email: string;
  fullName: string;
  roles: Role[];
  isActive: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface UserSummary {
  userId: string;
  email: string;
  fullName: string;
  roles: Role[];
  isActive: boolean;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
  requestedRole: Role;
}

// ---------- M2 Courses ----------
export type CourseStatus = "DRAFT" | "PUBLISHED" | "ARCHIVED";

export interface CourseSummary {
  courseId: number;
  title: string;
  description: string;
  category: string | null;
  status: CourseStatus;
  trainerId: string;
  trainerName: string;
  moduleCount: number;
  lessonCount: number;
  enrollmentCount: number;
  averageRating: number | null;
  reviewCount: number;
  updatedAt: string;
}

export interface CourseDetail {
  courseId: number;
  title: string;
  description: string;
  category: string | null;
  status: CourseStatus;
  trainerId: string;
  trainerName: string;
  modules: { moduleId: number; title: string; sequenceNo: number; lessonCount: number; assessmentCount: number }[];
  lessonCount: number;
  totalMinutes: number;
  enrollmentCount: number;
  averageRating: number | null;
  reviewCount: number;
  createdAt: string;
  updatedAt: string;
  viewer: {
    loggedIn: boolean;
    canEdit: boolean;
    canEnroll: boolean;
    enrollmentId: number | null;
    enrollmentStatus: EnrollmentStatus | null;
    progressPercent: number | null;
    reviewId: number | null;
  };
}

export interface CourseRequest {
  title: string;
  description: string;
  category?: string;
}

// ---------- M3 Content ----------
export type ApiLessonType = "VIDEO" | "TEXT" | "DOCUMENT" | "LINK";
export type ProgressStatus = "NOT_STARTED" | "IN_PROGRESS" | "COMPLETED";

export interface ApiLesson {
  id: number;
  moduleId: number;
  courseId: number;
  title: string;
  description: string | null;
  type: ApiLessonType;
  resourceUrl: string | null; // null while locked
  contentText: string | null; // null while locked
  durationMinutes: number | null;
  sequenceNo: number;
  required: boolean;
  locked: boolean; // true until the caller enrolls
}

export interface ApiModule {
  id: number;
  courseId: number;
  title: string;
  description: string | null;
  sequenceNo: number;
  lessons: ApiLesson[];
}

export interface CourseOutlineResponse {
  courseId: number;
  courseTitle: string;
  canManage: boolean;
  enrolled: boolean;
  modules: ApiModule[];
}

export interface CourseProgressResponse {
  courseId: number;
  requiredLessons: number;
  completedRequiredLessons: number;
  percent: number;
  completed: boolean;
  resumeLessonId: number | null;
  lessons: { lessonId: number; status: ProgressStatus; completedAt: string | null }[];
}

export interface ModuleSaveRequest {
  title: string;
  description?: string;
}

export interface LessonSaveRequest {
  title: string;
  description?: string;
  type: ApiLessonType;
  resourceUrl?: string;
  contentText?: string;
  durationMinutes?: number;
  required?: boolean;
}

// ---------- M4 Enrollment & Assessment ----------
export type EnrollmentStatus = "CONFIRMED" | "COMPLETED" | "REJECTED";

export interface EnrollmentSummary {
  enrollmentId: number;
  courseId: number;
  courseTitle: string;
  category: string | null;
  trainerName: string;
  status: EnrollmentStatus;
  enrolledAt: string;
  completedAt: string | null;
  progressPercent: number;
  reviewId: number | null;
}

export interface CourseLearner {
  enrollmentId: number;
  learnerId: string;
  learnerName: string;
  email: string;
  status: EnrollmentStatus;
  enrolledAt: string;
  completedAt: string | null;
  progressPercent: number;
}

export interface AssessmentSummary {
  assessmentId: number;
  title: string;
  description: string | null;
  moduleId: number;
  moduleTitle: string;
  passScore: number;
  questionCount: number;
  status: "DRAFT" | "PUBLISHED" | "ARCHIVED";
  attemptCount: number;
  bestScore: number | null;
  passed: boolean;
  maxAttempts: number | null; // attempts each learner gets; null = unlimited
  attemptsLeft: number | null; // the caller's attempts left; null = unlimited
}

export interface AssessmentOption {
  optionId: number;
  text: string;
  correct: boolean | null; // only filled in for the trainer/admin
}

export interface AssessmentDetail {
  assessmentId: number;
  courseId: number;
  courseTitle: string;
  moduleId: number;
  moduleTitle: string;
  title: string;
  description: string | null;
  passScore: number;
  status: "DRAFT" | "PUBLISHED" | "ARCHIVED";
  maxAttempts: number | null; // attempts each learner gets; null = unlimited
  attemptsLeft: number | null; // the caller's attempts left; null = unlimited
  questions: { questionId: number; text: string; sequenceNo: number; options: AssessmentOption[] }[];
}

export interface AssessmentSaveRequest {
  assessmentId?: number;
  moduleId?: number;
  title: string;
  description?: string;
  passScore: number;
  published?: boolean;
  questions: { text: string; options: { text: string; correct: boolean }[] }[];
}

export interface AttemptResult {
  attemptId: number;
  assessmentId: number;
  score: number;
  passed: boolean;
  passScore: number;
  correctCount: number;
  questionCount: number;
  submittedAt: string;
  courseCompleted: boolean;
}

export interface AttemptSummary {
  attemptId: number;
  assessmentId: number;
  assessmentTitle: string;
  score: number;
  passed: boolean;
  submittedAt: string;
  best: boolean;
}

export interface AttemptDetail {
  attemptId: number;
  assessmentId: number;
  assessmentTitle: string;
  courseId: number;
  courseTitle: string;
  learnerId: string;
  learnerName: string;
  score: number;
  passed: boolean;
  passScore: number;
  correctCount: number;
  questionCount: number;
  submittedAt: string;
  questions: {
    questionId: number;
    text: string;
    selectedOptionId: number | null;
    correctOptionId: number | null;
    correct: boolean;
    options: AssessmentOption[];
  }[];
}

// ---------- M5 Reviews ----------
export type ModerationStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface ReviewPublic {
  reviewId: number;
  rating: number;
  comment: string | null;
  reviewerName: string;
  moderationStatus: ModerationStatus;
  createdAt: string;
  mine: boolean;
}

export interface ReviewDetail {
  reviewId: number;
  enrollmentId: number;
  courseId: number;
  courseTitle: string;
  reviewerId: string;
  reviewerName: string;
  rating: number;
  comment: string | null;
  moderationStatus: ModerationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface RatingSummary {
  courseId: number;
  averageRating: number | null;
  totalReviews: number;
  distribution: Record<string, number>; // "1".."5" -> count
}

// ---------- M6 Notifications & Reports ----------
export interface NotificationSummary {
  notificationId: number;
  type: string;
  title: string;
  message: string | null;
  status: "UNREAD" | "READ" | "ARCHIVED";
  read: boolean;
  referenceType: "COURSE" | "ASSESSMENT" | "ATTEMPT" | "REVIEW" | null;
  referenceId: number | null;
  createdAt: string;
}

export interface ReportSummary {
  totalUsers: number;
  usersByRole: Record<Role, number>;
  totalPublishedCourses: number;
  totalEnrollments: number;
  activeEnrollments: number;
  completedEnrollments: number;
  averageCompletionPercent: number;
  averageCourseRating: number | null;
  pendingModerationCount: number;
  totalAttempts: number;
  assessmentPassRate: number;
  topCourses: { courseId: number; title: string; enrollments: number; averageRating: number | null; reviewCount: number }[];
}
