import styles from "./StarInput.module.css";

/* MOLECULE: StarInput — pick a 1-5 star rating. Works with the keyboard (it's a radio group). */
type StarInputProps = {
  value: number;
  onChange: (value: number) => void;
  name?: string;
};

const labels = ["", "Poor", "Fair", "Good", "Very good", "Excellent"];

export function StarInput({ value, onChange, name = "rating" }: StarInputProps) {
  return (
    <div className={styles.wrapper}>
      <div className={styles.stars} role="radiogroup" aria-label="Rating">
        {[1, 2, 3, 4, 5].map((n) => (
          <label key={n} className={styles.star} data-on={n <= value ? "true" : undefined}>
            <input type="radio" name={name} value={n} checked={value === n} onChange={() => onChange(n)} />
            <span aria-hidden>★</span>
            <span className={styles.srOnly}>{n} star{n > 1 ? "s" : ""}</span>
          </label>
        ))}
      </div>
      <span className={styles.caption}>{value ? labels[value] : "Choose a rating"}</span>
    </div>
  );
}
