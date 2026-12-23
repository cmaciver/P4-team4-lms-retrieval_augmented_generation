"use client";
/*
 * "use client" because the Mark-as-complete button reacts to clicks and
 * remembers its state (see ContentModuleList.tsx for the longer explanation).
 */
import { useState } from "react";
import type { Lesson } from "@/features/types/content.types";
import { markLessonComplete } from "@/features/services/content.service";
import { hasPassedEveryAssessment } from "@/features/services/assessment.service";
import { errorMessage, retryOnceIfForbidden } from "@/features/services/api.client";
import { Button } from "@/components/atoms/Button/Button";
import { StatusIcon } from "@/components/atoms/StatusIcon/StatusIcon";
import { Alert } from "@/components/molecules/Alert/Alert";
import { ContentLessonPager } from "@/components/molecules/ContentLessonPager/ContentLessonPager";
import styles from "./ContentLessonFooter.module.css";

/*
 * ORGANISM: ContentLessonFooter — "Mark as complete" + Previous/Next.
 * Clicking the button saves progress on the server (PUT /lessons/{id}/progress).
 * Only enrolled learners can track progress, so trainers/admins just see the pager.
 */
type ContentLessonFooterProps = {
  courseId: string;
  lesson: Lesson;
  prev?: Lesson;
  next?: Lesson;
  canTrackProgress?: boolean;
  onProgress?: (percent: number) => void;
};

export function ContentLessonFooter({ courseId, lesson, prev, next, canTrackProgress = true, onProgress }: ContentLessonFooterProps) {
  const [isComplete, setIsComplete] = useState(lesson.status === "complete");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [courseDone, setCourseDone] = useState(false);
  const [quizzesLeft, setQuizzesLeft] = useState(false); // lessons are done, but not every assessment is passed

  // Assessments are completed by passing them (M4), not by a button here.
  const canMarkComplete = canTrackProgress && lesson.type !== "assessment";

  async function save(completed: boolean) {
    setBusy(true);
    setError(null);
    try {
      const res = await retryOnceIfForbidden(() => markLessonComplete(lesson.id, completed), setNotice);
      setIsComplete(completed);
      // If we can't check the assessments, claim nothing: the enrollment is completed on the server either way
      const passed = res.completed ? await hasPassedEveryAssessment(courseId).catch(() => null) : null;
      setCourseDone(passed === true);
      setQuizzesLeft(passed === false);
      onProgress?.(res.percent);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setNotice(null);
      setBusy(false);
    }
  }

  return (
    <div className={styles.footer}>
      {notice && <Alert tone="info">{notice}</Alert>}
      {error && <Alert tone="error">{error}</Alert>}
      {courseDone && (
        <Alert
          tone="success"
          action={
            <Button size="sm" variant="success" href={`/courses/${courseId}/reviews`}>
              Leave a review
            </Button>
          }
        >
          🎉 You&apos;ve completed this course!
        </Alert>
      )}
      {quizzesLeft && (
        <Alert
          tone="info"
          action={
            <Button size="sm" variant="primary" href={`/courses/${courseId}/assessments`}>
              Go to assessments
            </Button>
          }
        >
          That&apos;s every required lesson. Pass the assessments to finish the course.
        </Alert>
      )}
      {canMarkComplete && (
        <div className={styles.completeRow}>
          {isComplete ? (
            <>
              <span className={styles.done}>
                <StatusIcon done /> Lesson complete
              </span>
              <Button onClick={() => save(false)} disabled={busy}>
                Mark as not complete
              </Button>
            </>
          ) : (
            <Button variant="primary" onClick={() => save(true)} disabled={busy}>
              {busy ? "Saving…" : "Mark as complete"}
            </Button>
          )}
        </div>
      )}
      <ContentLessonPager courseId={courseId} prev={prev} next={next} />
    </div>
  );
}
