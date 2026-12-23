import type { AttemptDetail } from "@/features/types/api.types";
import { Badge } from "@/components/atoms/Badge/Badge";
import { formatDateTime, percent } from "@/features/utils/format";
import styles from "./AssessmentAttemptReview.module.css";

/*
 * ORGANISM: AssessmentAttemptReview (M4) — every question of a submitted attempt,
 * with the learner's answer and the correct one highlighted.
 */
export function AssessmentAttemptReview({ attempt }: { attempt: AttemptDetail }) {
  return (
    <div className={styles.wrapper}>
      <section className={styles.summary}>
        <div>
          <p className={styles.label}>Score</p>
          <p className={styles.score}>{percent(attempt.score)}</p>
        </div>
        <div>
          <p className={styles.label}>Result</p>
          {attempt.passed ? <Badge tone="success">Passed</Badge> : <Badge tone="danger">Not passed</Badge>}
        </div>
        <div>
          <p className={styles.label}>Correct</p>
          <p className={styles.value}>
            {attempt.correctCount} / {attempt.questionCount}
          </p>
        </div>
        <div>
          <p className={styles.label}>Pass mark</p>
          <p className={styles.value}>{percent(attempt.passScore)}</p>
        </div>
        <div>
          <p className={styles.label}>Submitted</p>
          <p className={styles.value}>{formatDateTime(attempt.submittedAt)}</p>
        </div>
      </section>

      <ol className={styles.questions}>
        {attempt.questions.map((q, i) => (
          <li key={q.questionId} className={styles.question} data-correct={q.correct || undefined}>
            <div className={styles.questionTop}>
              <p className={styles.text}>
                <span className={styles.number}>{i + 1}</span> {q.text}
              </p>
              {q.correct ? <Badge tone="success">Correct</Badge> : <Badge tone="danger">Incorrect</Badge>}
            </div>
            <ul className={styles.options}>
              {q.options.map((o) => {
                const picked = o.optionId === q.selectedOptionId;
                const right = o.optionId === q.correctOptionId;
                return (
                  <li key={o.optionId} className={styles.option} data-right={right || undefined} data-wrong={(picked && !right) || undefined}>
                    <span>{o.text}</span>
                    <span className={styles.tag}>
                      {picked && "Your answer"}
                      {picked && right && " · "}
                      {right && "Correct answer"}
                    </span>
                  </li>
                );
              })}
            </ul>
          </li>
        ))}
      </ol>
    </div>
  );
}
