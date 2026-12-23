"use client";

import { useRouter } from "next/navigation";
import { createCourse, fetchCategories } from "@/features/services/course.service";
import { useApi } from "@/hooks/useApi";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { CourseForm } from "@/components/organisms/CourseForm/CourseForm";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import styles from "./page.module.css";

/* PAGE: /courses/create — a trainer starts a new course (saved as a DRAFT) (M2). */
export default function CreateCoursePage() {
  return (
    <AppLayout roles={["TRAINER", "ADMIN"]}>
      <CreateCourse />
    </AppLayout>
  );
}

function CreateCourse() {
  const router = useRouter();
  const categories = useApi(() => fetchCategories(), []);
  return (
    <>
      <PageHeader title="New course" subtitle="It starts as a draft. Add modules and lessons, then publish it when it's ready." />
      <section className={styles.card}>
        <CourseForm
          categories={categories.data ?? []}
          submitLabel="Create course"
          onSubmit={async (values) => {
            const course = await createCourse(values);
            router.push(`/courses/${course.courseId}/edit?tab=content`);
          }}
        />
      </section>
    </>
  );
}
