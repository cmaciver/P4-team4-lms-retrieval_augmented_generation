import styles from "./Spinner.module.css";

/* ATOM: Spinner — a small rotating circle shown while something loads. */
export function Spinner({ label = "Loading" }: { label?: string }) {
  return <span className={styles.spinner} role="status" aria-label={label} />;
}
