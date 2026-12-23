import styles from "./Alert.module.css";

/* MOLECULE: Alert — a colored message box. Errors are announced to screen readers right away. */
type AlertProps = {
  tone?: "error" | "success" | "info" | "warning";
  children: React.ReactNode;
  action?: React.ReactNode;
};

export function Alert({ tone = "info", children, action }: AlertProps) {
  return (
    <div className={`${styles.alert} ${styles[tone]}`} role={tone === "error" ? "alert" : "status"}>
      <span className={styles.text}>{children}</span>
      {action}
    </div>
  );
}
