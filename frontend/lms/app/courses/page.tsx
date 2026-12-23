"use client";

import { useEffect, useState } from "react";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Button } from "@/components/atoms/Button/Button";
import { CourseCard } from "@/components/organisms/CourseCard/CourseCard";
import { fetchCategories, searchCourses } from "@/features/services/course.service";
import { useApi } from "@/hooks/useApi";
import styles from "./page.module.css";

/* PAGE: /courses — browse and search the published course catalogue (M2). */
export default function CatalogPage() {
  return (
    <AppLayout>
      <Catalog />
    </AppLayout>
  );
}

function Catalog() {
  const [text, setText] = useState("");
  const [q, setQ] = useState("");
  const [category, setCategory] = useState("");
  const [sort, setSort] = useState("title,asc");

  // search 300 ms after the user stops typing
  useEffect(() => {
    const timer = setTimeout(() => setQ(text.trim()), 300);
    return () => clearTimeout(timer);
  }, [text]);

  const categories = useApi(() => fetchCategories(), []);
  const courses = useApi(() => searchCourses({ q, category, sort }), [q, category, sort]);
  const list = courses.data?.content ?? [];

  return (
    <>
      <PageHeader title="Browse courses" subtitle="Find something new to learn. Open a course to see its lessons and reviews." />

      <div className={styles.filters} role="search">
        <input
          type="search"
          className={styles.search}
          placeholder="Search by title, topic or category…"
          aria-label="Search courses"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <select className={styles.select} aria-label="Category" value={category} onChange={(e) => setCategory(e.target.value)}>
          <option value="">All categories</option>
          {categories.data?.map((c) => (
            <option key={c} value={c}>
              {c}
            </option>
          ))}
        </select>
        <select className={styles.select} aria-label="Sort" value={sort} onChange={(e) => setSort(e.target.value)}>
          <option value="title,asc">Title A–Z</option>
          <option value="updatedAt,desc">Recently updated</option>
          <option value="category,asc">Category</option>
        </select>
      </div>

      <PageStatus loading={courses.loading && !courses.data} error={courses.error} onRetry={courses.reload} />

      {courses.data && (
        <>
          <p className={styles.count}>
            {courses.data.totalElements} course{courses.data.totalElements === 1 ? "" : "s"}
          </p>
          {list.length === 0 ? (
            <EmptyState
              title="No courses match"
              action={
                <Button
                  onClick={() => {
                    setText("");
                    setCategory("");
                  }}
                >
                  Clear filters
                </Button>
              }
            >
              Try a different search or category.
            </EmptyState>
          ) : (
            <div className={styles.grid}>
              {list.map((c) => (
                <CourseCard key={c.courseId} course={c} />
              ))}
            </div>
          )}
        </>
      )}
    </>
  );
}
