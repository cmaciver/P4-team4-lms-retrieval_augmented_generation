import { ProgressBar } from "@/components/atoms/ProgressBar/ProgressBar";
import styles from "./ContentProgressCard.module.css";

/* ORGANISM: ContentProgressCard — "Course progress … 4 of 9 … 44%" + bar. */
type Props = { done: number; total: number; percent: number };

export function ContentProgressCard({ done, total, percent }: Props) {
  return (
    <section className={styles.card}>
      <div className={styles.row}>
        <h2 className={styles.title}>Course progress</h2>
        <p className={styles.summary}>
          {done} of {total} required lessons complete · <strong>{percent}%</strong>
        </p>
      </div>
      <ProgressBar value={percent} />
    </section>
  );
}
