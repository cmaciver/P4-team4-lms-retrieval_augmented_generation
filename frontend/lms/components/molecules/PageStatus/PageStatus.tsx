import { Spinner } from "@/components/atoms/Spinner/Spinner";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./PageStatus.module.css";

/*
 * MOLECULE: PageStatus — the "Loading…" or "Couldn't load" box a page shows
 * before its data is ready. Pass onRetry to offer a "Try again" button.
 */
type PageStatusProps = {
  loading?: boolean;
  error?: string | null;
  onRetry?: () => void;
  label?: string;
};

export function PageStatus({ loading, error, onRetry, label = "Loading…" }: PageStatusProps) {
  if (error) {
    return (
      <div className={`${styles.box} ${styles.error}`} role="alert">
        <p>{error}</p>
        {onRetry && (
          <Button size="sm" onClick={onRetry}>
            Try again
          </Button>
        )}
      </div>
    );
  }
  if (loading) {
    return (
      <div className={styles.box}>
        <Spinner />
        <span>{label}</span>
      </div>
    );
  }
  return null;
}
