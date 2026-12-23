import styles from "./StatusIcon.module.css";

/*
 * ATOM: StatusIcon — green check when done, empty circle when not.
 * <svg> is just HTML for drawing shapes; the "d" strings are drawing paths.
 */
export function StatusIcon({ done }: { done: boolean }) {
  if (done) {
    return (
      <svg className={styles.icon} viewBox="0 0 24 24" aria-label="Complete">
        <circle cx="12" cy="12" r="11" fill="var(--color-success)" />
        <path d="M7.5 12.5l3 3 6-6.5" fill="none" stroke="white" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
    );
  }
  return (
    <svg className={styles.icon} viewBox="0 0 24 24" aria-label="Not started">
      <circle cx="12" cy="12" r="10.5" fill="none" stroke="var(--color-text-faint)" strokeWidth="1.5" />
    </svg>
  );
}
