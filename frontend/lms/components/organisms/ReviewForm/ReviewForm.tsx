"use client";

import { useState } from "react";
import { createReview, updateReview } from "@/features/services/review.service";
import { errorMessage, retryOnceIfForbidden } from "@/features/services/api.client";
import { StarInput } from "@/components/molecules/StarInput/StarInput";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./ReviewForm.module.css";

/*
 * ORGANISM: ReviewForm (M5) — rate a course you completed, or edit your review.
 * New and edited reviews wait for an admin to approve them before they're public.
 */
type Props = {
  enrollmentId: number;
  existing?: { reviewId: number; rating: number; comment: string | null };
  onSaved: () => void;
  onCancel?: () => void;
};

export function ReviewForm({ enrollmentId, existing, onSaved, onCancel }: Props) {
  const [rating, setRating] = useState(existing?.rating ?? 0);
  const [comment, setComment] = useState(existing?.comment ?? "");
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!rating) {
      setError("Choose a star rating.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      if (existing) await updateReview(existing.reviewId, rating, comment.trim());
      else await retryOnceIfForbidden(() => createReview(enrollmentId, rating, comment.trim()), setNotice);
      onSaved();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setNotice(null);
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      <h2 className={styles.heading}>{existing ? "Edit your review" : "Review this course"}</h2>
      <StarInput value={rating} onChange={setRating} />
      <FormField label="Your thoughts" htmlFor="comment" hint="Optional. What did you like? What could be better?">
        <textarea id="comment" rows={4} maxLength={2000} value={comment} onChange={(e) => setComment(e.target.value)} />
      </FormField>
      {notice && <Alert tone="info">{notice}</Alert>}
      {error && <Alert tone="error">{error}</Alert>}
      <div className={styles.actions}>
        <Button type="submit" variant="primary" disabled={busy}>
          {busy ? "Sending…" : existing ? "Save changes" : "Submit review"}
        </Button>
        {onCancel && <Button onClick={onCancel}>Cancel</Button>}
      </div>
      <p className={styles.note}>Reviews are checked by an admin before they appear publicly.</p>
    </form>
  );
}
