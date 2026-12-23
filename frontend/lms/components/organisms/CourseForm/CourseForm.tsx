"use client";

import { useState } from "react";
import type { CourseRequest } from "@/features/types/api.types";
import { ApiError, errorMessage } from "@/features/services/api.client";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./CourseForm.module.css";

/* ORGANISM: CourseForm (M2) — title, category and description, for creating or editing a course. */
type Errors = Partial<Record<keyof CourseRequest, string>>;

export function validateCourse(v: CourseRequest): Errors {
  const errors: Errors = {};
  if (!v.title.trim()) errors.title = "Enter a course title.";
  else if (v.title.trim().length > 200) errors.title = "Keep the title under 200 characters.";
  if (!v.description.trim()) errors.description = "Describe what learners will get from the course.";
  else if (v.description.length > 2000) errors.description = "Keep the description under 2000 characters.";
  if ((v.category ?? "").length > 100) errors.category = "Keep the category under 100 characters.";
  return errors;
}

type Props = {
  initial?: CourseRequest;
  categories?: string[];
  submitLabel: string;
  disabled?: boolean;
  onSubmit: (values: CourseRequest) => Promise<void>;
};

export function CourseForm({ initial, categories = [], submitLabel, disabled = false, onSubmit }: Props) {
  const [values, setValues] = useState<CourseRequest>(initial ?? { title: "", description: "", category: "" });
  const [errors, setErrors] = useState<Errors>({});
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const set = (field: keyof CourseRequest) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
    setValues((v) => ({ ...v, [field]: e.target.value }));

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const found = validateCourse(values);
    setErrors(found);
    if (Object.keys(found).length) return;
    setBusy(true);
    setError(null);
    try {
      await onSubmit({ title: values.title.trim(), description: values.description.trim(), category: values.category?.trim() });
    } catch (err) {
      if (err instanceof ApiError) setErrors(err.fieldErrors as Errors);
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      {error && <Alert tone="error">{error}</Alert>}
      <FormField label="Title" htmlFor="course-title" required error={errors.title}>
        <input id="course-title" type="text" value={values.title} onChange={set("title")} disabled={disabled} />
      </FormField>
      <FormField label="Category" htmlFor="course-category" error={errors.category} hint="e.g. Programming, Data, Cloud">
        <input id="course-category" type="text" list="course-categories" value={values.category ?? ""} onChange={set("category")} disabled={disabled} />
      </FormField>
      <datalist id="course-categories">
        {categories.map((c) => (
          <option key={c} value={c} />
        ))}
      </datalist>
      <FormField label="Description" htmlFor="course-description" required error={errors.description}>
        <textarea id="course-description" rows={5} value={values.description} onChange={set("description")} disabled={disabled} />
      </FormField>
      {!disabled && (
        <div>
          <Button type="submit" variant="primary" disabled={busy}>
            {busy ? "Saving…" : submitLabel}
          </Button>
        </div>
      )}
    </form>
  );
}
