import styles from "./Badge.module.css";

/* ATOM: Badge — a small colored pill like "Complete", "Draft" or "Pending". */
export type BadgeTone = "success" | "info" | "warning" | "danger" | "neutral";

type BadgeProps = {
  tone: BadgeTone;
  children: React.ReactNode;
};

export function Badge({ tone, children }: BadgeProps) {
  return <span className={`${styles.badge} ${styles[tone]}`}>{children}</span>;
}
