"use client";

import { useState } from "react";
import type { AssessmentDetail, AttemptResult } from "@/features/types/api.types";
import { submitAttempt } from "@/features/services/assessment.service";
import { errorMessage } from "@/features/services/api.client";
import { Button } from "@/components/atoms/Button/Button";
import { Alert } from "@/components/molecules/Alert/Alert";
import { percent } from "@/features/utils/format";
import styles from "./AssessmentTaker.module.css";

/*
 * ORGANISM: AssessmentTaker (M4) — answer every question, submit, see your score.
 * Grading happens on the server; the correct answers are never sent to the browser
 * until after you submit (see the attempt review page).
 */
type Props = {
  assessment: AssessmentDetail;
  onSubmitted?: (result: AttemptResult) => void;
};

export function AssessmentTaker({ assessment, onSubmitted }: Props) {
  const [answers, setAnswers] = useState<Record<number, number>>({});
  const [result, setResult] = useState<AttemptResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [tried, setTried] = useState(false);
  // Attempts left right now (null = unlimited). Counts down as you submit on this page.
  const [left, setLeft] = useState(assessment.attemptsLeft);

  const answered = Object.keys(answers).length;
  const total = assessment.questions.length;

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setTried(true);
    if (answered < total) {
      setError(`Answer every question first (${answered} of ${total} answered).`);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const res = await submitAttempt(
        assessment.assessmentId,
        assessment.questions.map((q) => ({ questionId: q.questionId, selectedOptionId: answers[q.questionId] })),
      );
      setResult(res);
      setLeft((n) => (n === null ? null : Math.max(0, n - 1)));
      onSubmitted?.(res);
      window.scrollTo({ top: 0, behavior: "smooth" });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  function retry() {
    setAnswers({});
    setResult(null);
    setTried(false);
  }

  if (result) {
    return (
      <section className={`${styles.result} ${result.passed ? styles.pass : styles.fail}`} aria-live="polite">
        <p className={styles.resultLabel}>{result.passed ? "You passed!" : "Not passed yet"}</p>
        <p className={styles.score}>{percent(result.score)}</p>
        <p className={styles.resultText}>
          {result.correctCount} of {result.questionCount} correct · pass mark {percent(result.passScore)}
        </p>
        {result.courseCompleted && (
          <Alert tone="success">🎉 That completes the course! You can now leave a review.</Alert>
        )}
        <div className={styles.resultActions}>
          <Button variant="primary" href={`/attempts/${result.attemptId}`}>
            Review your answers
          </Button>
          {result.courseCompleted ? (
            <Button variant="success" href={`/courses/${assessment.courseId}/reviews`}>
              Leave a review
            </Button>
          ) : (
            <Button href={`/courses/${assessment.courseId}/modules`}>Back to course</Button>
          )}
          {!result.passed && left !== 0 && (
            <Button onClick={retry}>Try again{left !== null && ` (${left} left)`}</Button>
          )}
        </div>
        {!result.passed && left === 0 && <p className={styles.resultText}>That was your last attempt.</p>}
      </section>
    );
  }

  if (left === 0) {
    return (
      <Alert tone="warning">
        You&apos;ve used all {assessment.maxAttempts} {assessment.maxAttempts === 1 ? "attempt" : "attempts"} for this
        assessment. Your attempts are on the course&apos;s Assessments page.
      </Alert>
    );
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      <p className={styles.progress} aria-live="polite">
        {answered} of {total} answered
        {left !== null && ` · ${left} ${left === 1 ? "attempt" : "attempts"} left`}
      </p>
      {assessment.questions.map((q, i) => {
        const missing = tried && answers[q.questionId] === undefined;
        return (
          <fieldset key={q.questionId} className={styles.question} data-missing={missing || undefined}>
            <legend className={styles.legend}>
              <span className={styles.number}>{i + 1}</span>
              {q.text}
            </legend>
            <div className={styles.options}>
              {q.options.map((o) => (
                <label key={o.optionId} className={styles.option} data-checked={answers[q.questionId] === o.optionId || undefined}>
                  <input
                    type="radio"
                    name={`q${q.questionId}`}
                    value={o.optionId}
                    checked={answers[q.questionId] === o.optionId}
                    onChange={() => setAnswers((a) => ({ ...a, [q.questionId]: o.optionId }))}
                  />
                  <span>{o.text}</span>
                </label>
              ))}
            </div>
            {missing && <p className={styles.missing}>Choose an answer.</p>}
          </fieldset>
        );
      })}
      {error && <Alert tone="error">{error}</Alert>}
      <div>
        <Button type="submit" variant="primary" disabled={busy}>
          {busy ? "Submitting…" : "Submit answers"}
        </Button>
      </div>
    </form>
  );
}
