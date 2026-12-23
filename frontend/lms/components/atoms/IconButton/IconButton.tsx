import styles from "./IconButton.module.css";

/*
 * ATOM: IconButton — a small square button with only a symbol on it,
 * like the ↑ ↓ arrows used to reorder modules and lessons.
 * Because there's no text, `label` is required: screen readers read it out.
 */
type IconButtonProps = {
  label: string;
  onClick: () => void;
  disabled?: boolean;
  children: React.ReactNode;
};

export function IconButton({ label, onClick, disabled = false, children }: IconButtonProps) {
  return (
    <button type="button" className={styles.iconButton} aria-label={label} title={label} onClick={onClick} disabled={disabled}>
      {children}
    </button>
  );
}
