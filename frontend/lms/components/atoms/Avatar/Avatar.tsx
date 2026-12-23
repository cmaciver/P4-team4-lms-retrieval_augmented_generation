import styles from "./Avatar.module.css";

/* ATOM: Avatar — a circle with the user's initials. */
export function Avatar({ initials }: { initials: string }) {
  return <span className={styles.avatar}>{initials}</span>;
}
