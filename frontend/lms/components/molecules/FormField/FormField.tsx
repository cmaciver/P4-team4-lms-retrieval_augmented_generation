import styles from "./FormField.module.css";

/*
 * MOLECULE: FormField — a label + one input + an optional hint and error.
 * The input itself is passed in as `children`, so the same wrapper works
 * for text boxes, number boxes and text areas.
 *
 * Accessibility: `htmlFor` must match the input's `id`, so clicking the
 * label focuses the input. The input should also set
 * aria-describedby={`${htmlFor}-error`} so screen readers read the error.
 */
type FormFieldProps = {
  label: string;
  htmlFor: string;
  required?: boolean;
  hint?: string;
  error?: string;
  children: React.ReactNode;
};

export function FormField({ label, htmlFor, required = false, hint, error, children }: FormFieldProps) {
  return (
    <div className={styles.field} data-invalid={error ? "true" : undefined}>
      <label htmlFor={htmlFor} className={styles.label}>
        {label}
        {required && <span className={styles.required}> *</span>}
      </label>
      {children}
      {error && (
        <span id={`${htmlFor}-error`} className={styles.error}>
          {error}
        </span>
      )}
      {hint && <span className={styles.hint}>{hint}</span>}
    </div>
  );
}
