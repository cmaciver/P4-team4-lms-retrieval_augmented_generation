import { Badge } from "@/components/atoms/Badge/Badge";
import styles from "./ContentModuleHeader.module.css";

/*
 * MOLECULE: ContentModuleHeader — the clickable top of each module card.
 * It doesn't remember if it's open; the parent tells it (`isOpen`) and
 * it calls `onToggle` when clicked. This is called a "controlled" component.
 */
type ContentModuleHeaderProps = {
  number: number;
  title: string;
  done: number;
  total: number;
  isOpen: boolean;
  onToggle: () => void;
};

export function ContentModuleHeader({ number, title, done, total, isOpen, onToggle }: ContentModuleHeaderProps) {
  const complete = total > 0 && done === total;

  return (
    <button type="button" className={styles.header} onClick={onToggle} aria-expanded={isOpen}>
      <svg
        className={styles.chevron}
        data-open={isOpen}
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      >
        <path d="M6 9l6 6 6-6" />
      </svg>

      <span className={styles.text}>
        <span className={styles.eyebrow}>Module {number}</span>
        <span className={styles.title}>{title}</span>
      </span>

      {complete ? (
        <Badge tone="success">Complete</Badge>
      ) : (
        <span className={styles.count}>
          {done} / {total} done
        </span>
      )}
    </button>
  );
}
