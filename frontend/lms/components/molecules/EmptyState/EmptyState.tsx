import styles from "./EmptyState.module.css";

/* MOLECULE: EmptyState — what to show when a list has nothing in it yet. */
type EmptyStateProps = {
  title: string;
  children?: React.ReactNode;
  action?: React.ReactNode;
};

export function EmptyState({ title, children, action }: EmptyStateProps) {
  return (
    <div className={styles.empty}>
      <p className={styles.title}>{title}</p>
      {children && <p className={styles.text}>{children}</p>}
      {action}
    </div>
  );
}
