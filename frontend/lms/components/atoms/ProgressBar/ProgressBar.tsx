import styles from "./ProgressBar.module.css";

/*
 * ATOM: ProgressBar
 * `value` is 0–100. The role/aria attributes let screen readers announce it.
 */
export function ProgressBar({ value }: { value: number }) {
  return (
    <div className={styles.track} role="progressbar" aria-valuenow={value} aria-valuemin={0} aria-valuemax={100}>
      {/* style={{...}} sets inline CSS — here, how wide the green part is */}
      <div className={styles.fill} style={{ width: `${value}%` }} />
    </div>
  );
}
