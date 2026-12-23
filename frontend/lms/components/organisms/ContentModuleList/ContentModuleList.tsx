"use client";
/*
 * ^ "use client" — IMPORTANT LINE.
 * By default Next.js components run on the SERVER and send plain HTML.
 * Anything that reacts to clicks or remembers things (useState) must run
 * in the BROWSER, so it needs "use client" at the very top.
 * Everything this file imports also runs in the browser.
 */

import { useState } from "react";
import type { Course } from "@/features/types/content.types";
import { findResumeLesson, getCourseProgress, itemHref } from "@/features/utils/content.progress";
import { Button } from "@/components/atoms/Button/Button";
import { ContentProgressCard } from "@/components/organisms/ContentProgressCard/ContentProgressCard";
import { ContentModuleAccordion } from "@/components/organisms/ContentModuleAccordion/ContentModuleAccordion";
import styles from "./ContentModuleList.module.css";

/*
 * ORGANISM: ContentModuleList — title row, progress card, and all module cards.
 * It owns the one piece of "state" on this page: which modules are open.
 */
export function ContentModuleList({ course }: { course: Course }) {
  // useState = a variable React remembers between clicks.
  // `openIds` is the current value; calling `setOpenIds` changes it and
  // makes React redraw the parts of the page that use it.
  // We start with every module open.
  const [openIds, setOpenIds] = useState<string[]>(course.modules.map((m) => m.id));

  const anyOpen = openIds.length > 0;
  const progress = getCourseProgress(course);
  const resume = findResumeLesson(course);

  function toggleModule(id: string) {
    setOpenIds((current) =>
      current.includes(id) ? current.filter((x) => x !== id) : [...current, id],
    );
  }

  function toggleAll() {
    setOpenIds(anyOpen ? [] : course.modules.map((m) => m.id));
  }

  return (
    <div className={styles.wrapper}>
      <div className={styles.titleRow}>
        <h1 className={styles.title}>Modules</h1>
        <div className={styles.actions}>
          <Button onClick={toggleAll}>{anyOpen ? "Collapse all" : "Expand all"}</Button>
          {resume && (
            <Button variant="primary" href={itemHref(course.id, resume)}>
              <svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor" aria-hidden>
                <path d="M6 4v16l14-8z" />
              </svg>
              Resume: {resume.title}
            </Button>
          )}
        </div>
      </div>

      <ContentProgressCard {...progress} />

      {course.modules.map((module) => (
        <ContentModuleAccordion
          key={module.id}
          module={module}
          courseId={course.id}
          isOpen={openIds.includes(module.id)}
          onToggle={() => toggleModule(module.id)}
        />
      ))}
    </div>
  );
}
