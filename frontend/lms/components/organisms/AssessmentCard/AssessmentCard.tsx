"use client";

import { useState } from "react";
import Link from "next/link";
import type { AssessmentSummary, AttemptSummary } from "@/features/types/api.types";
import { fetchAttempts, setAttemptLimit } from "@/features/services/assessment.service";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Button } from "@/components/atoms/Button/Button";
import { AssessmentAttemptLimit } from "@/components/molecules/AssessmentAttemptLimit/AssessmentAttemptLimit";
import { formatDateTime, percent } from "@/features/utils/format";
import styles from "./AssessmentCard.module.css";

/*
 * ORGANISM: AssessmentCard (M4) — one quiz: what it covers, the learner's best score,
 * and their attempt history (opened on demand). Trainers also set how many attempts
 * each learner gets; when a learner has none left, the take button disappears.
 */
type Props = {
  assessment: AssessmentSummary;
  canTake: boolean;   // an enrolled learner
  canEdit: boolean;   // the course's trainer or an admin
};

export function AssessmentCard({ assessment: a, canTake, canEdit }: Props) {
  const [history, setHistory] = useState<AttemptSummary[] | null>(null);
  const [showHistory, setShowHistory] = useState(false);

  function toggleHistory() {
    const next = !showHistory;
    setShowHistory(next);
    if (next && !history) fetchAttempts(a.assessmentId).then(setHistory, () => setHistory([]));
  }

  const outOfAttempts = a.attemptsLeft === 0;
  const takeLabel = a.passed ? "Take again" : a.attemptCount ? "Try again" : "Start assessment";
  const leftText = a.attemptsLeft !== null && a.attemptCount > 0 ? ` (${a.attemptsLeft} left)` : "";

  return (
    <article className={styles.card}>
      <div className={styles.top}>
        <div>
          <p className={styles.module}>{a.moduleTitle}</p>
          <h2 className={styles.title}>{a.title}</h2>
          {a.description && <p className={styles.description}>{a.description}</p>}
        </div>
        {!canTake ? (
          // Trainers/admins don't take it themselves, so show whether learners can see it instead
          <Badge tone={a.status === "PUBLISHED" ? "success" : a.status === "DRAFT" ? "warning" : "neutral"}>
            {a.status === "PUBLISHED" ? "Published" : a.status === "DRAFT" ? "Draft" : "Archived"}
          </Badge>
        ) : a.passed ? (
          <Badge tone="success">Passed</Badge>
        ) : outOfAttempts ? (
          <Badge tone="danger">No attempts left</Badge>
        ) : a.attemptCount > 0 ? (
          <Badge tone="warning">Not passed yet</Badge>
        ) : a.status !== "PUBLISHED" ? (
          <Badge tone="neutral">{a.status.toLowerCase()}</Badge>
        ) : (
          <Badge tone="info">Not started</Badge>
        )}
      </div>

      <dl className={styles.facts}>
        <div>
          <dt>Questions</dt>
          <dd>{a.questionCount}</dd>
        </div>
        <div>
          <dt>Pass mark</dt>
          <dd>{percent(a.passScore)}</dd>
        </div>
        {canTake && (
          <>
            <div>
              <dt>Best score</dt>
              <dd>{percent(a.bestScore)}</dd>
            </div>
            <div>
              <dt>Attempts</dt>
              <dd>{a.maxAttempts === null ? a.attemptCount : `${a.attemptCount} of ${a.maxAttempts}`}</dd>
            </div>
          </>
        )}
      </dl>

      <div className={styles.actions}>
        {canTake && a.status === "PUBLISHED" && !outOfAttempts && (
          <Button variant={a.passed ? "secondary" : "primary"} href={`/assessments/${a.assessmentId}`}>
            {takeLabel}
            {leftText}
          </Button>
        )}
        {canEdit && (
          <>
            <Button href={`/assessments/${a.assessmentId}`}>Preview</Button>
            <Button href={`/assessments/${a.assessmentId}/edit`}>Edit</Button>
          </>
        )}
        {(a.attemptCount > 0 || canEdit) && (
          <Button variant="ghost" onClick={toggleHistory}>
            {showHistory ? "Hide attempts" : canEdit ? "All attempts" : "Your attempts"}
          </Button>
        )}
      </div>

      {canEdit && (
        <AssessmentAttemptLimit
          id={`attempt-limit-${a.assessmentId}`}
          value={a.maxAttempts}
          onSave={(max) => setAttemptLimit(a.assessmentId, max)}
        />
      )}

      {showHistory && (
        <div className={styles.history}>
          {history === null && <p className={styles.muted}>Loading…</p>}
          {history?.length === 0 && <p className={styles.muted}>No attempts yet.</p>}
          {history && history.length > 0 && (
            <table className={styles.table}>
              <thead>
                <tr>
                  <th>Submitted</th>
                  <th>Score</th>
                  <th>Result</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {history.map((t) => (
                  <tr key={t.attemptId}>
                    <td>
                      {formatDateTime(t.submittedAt)} {t.best && <Badge tone="info">best</Badge>}
                    </td>
                    <td>{percent(t.score)}</td>
                    <td>{t.passed ? <Badge tone="success">Passed</Badge> : <Badge tone="danger">Failed</Badge>}</td>
                    <td>
                      <Link href={`/attempts/${t.attemptId}`}>Review</Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </article>
  );
}
