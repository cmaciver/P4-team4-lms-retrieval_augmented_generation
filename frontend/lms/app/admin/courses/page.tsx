"use client";

import { useState } from "react";
import { archiveCourse, fetchAllCourses, publishCourse } from "@/features/services/course.service";
import { errorMessage } from "@/features/services/api.client";
import type { CourseStatus } from "@/features/types/api.types";
import { useApi } from "@/hooks/useApi";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { CourseTable } from "@/components/organisms/CourseTable/CourseTable";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/* PAGE: /admin/courses — every course in any status; admins can publish or archive (M2). */
export default function AdminCoursesPage() {
  return (
    <AppLayout roles={["ADMIN"]}>
      <AdminCourses />
    </AppLayout>
  );
}

function AdminCourses() {
  const [status, setStatus] = useState<CourseStatus | "">("");
  const [message, setMessage] = useState<{ tone: "success" | "error"; text: string } | null>(null);
  const courses = useApi(() => fetchAllCourses(status || undefined), [status]);

  async function change(courseId: number, title: string, action: "publish" | "archive") {
    setMessage(null);
    try {
      await (action === "publish" ? publishCourse(courseId) : archiveCourse(courseId));
      setMessage({ tone: "success", text: `"${title}" was ${action === "publish" ? "published" : "archived"}.` });
      courses.reload();
    } catch (err) {
      setMessage({ tone: "error", text: errorMessage(err) });
    }
  }

  return (
    <>
      <PageHeader title="Courses" subtitle="All courses from every trainer, including drafts and archived ones." />
      {message && <Alert tone={message.tone}>{message.text}</Alert>}
      <div>
        <select className={styles.select} aria-label="Filter by status" value={status} onChange={(e) => setStatus(e.target.value as CourseStatus | "")}>
          <option value="">Any status</option>
          <option value="PUBLISHED">Published</option>
          <option value="DRAFT">Draft</option>
          <option value="ARCHIVED">Archived</option>
        </select>
      </div>
      <PageStatus loading={courses.loading && !courses.data} error={courses.error} onRetry={courses.reload} />
      {courses.data && (
        <CourseTable
          courses={courses.data.content}
          showTrainer
          actions={(c) => (
            <>
              <Button size="sm" href={`/courses/${c.courseId}/edit`}>
                Manage
              </Button>
              {c.status !== "PUBLISHED" ? (
                <Button size="sm" variant="success" onClick={() => change(c.courseId, c.title, "publish")}>
                  Publish
                </Button>
              ) : (
                <Button size="sm" variant="danger" onClick={() => change(c.courseId, c.title, "archive")}>
                  Archive
                </Button>
              )}
            </>
          )}
        />
      )}
    </>
  );
}
