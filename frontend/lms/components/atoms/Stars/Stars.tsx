import styles from "./Stars.module.css";

/* ATOM: Stars — shows a 0-5 rating as filled/empty stars (read-only). */
export function Stars({ value, size = 16 }: { value: number; size?: number }) {
  const rounded = Math.round(value);
  return (
    <span className={styles.stars} role="img" aria-label={`${value} out of 5 stars`} style={{ fontSize: size }}>
      {[1, 2, 3, 4, 5].map((n) => (
        <span key={n} className={n <= rounded ? styles.on : styles.off} aria-hidden>
          ★
        </span>
      ))}
    </span>
  );
}
