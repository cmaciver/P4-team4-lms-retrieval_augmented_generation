"use client";

import { useState } from "react";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./AssessmentAttemptLimit.module.css";

/*
 * MOLECULE: AssessmentAttemptLimit (M4) — the trainer's "Attempts allowed" setting
 * for one assessment. Leave the box empty for unlimited attempts.
 * It only collects the number; the parent decides how to save it (onSave).
 */
type Props = {
  id: string; // unique per assessment, so the label points at the right box
  value: number | null;
  onSave: (maxAttempts: number | null) => Promise<void>;
};

export function AssessmentAttemptLimit({ id, value, onSave }: Props) {
  const [text, setText] = useState(value === null ? "" : String(value));
  const [saved, setSaved] = useState(value);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const trimmed = text.trim();
  const parsed = trimmed === "" ? null : Number(trimmed);
  const changed = parsed !== saved;

  async function save() {
    setStatus(null);
    if (parsed !== null && (!Number.isInteger(parsed) || parsed < 1 || parsed > 100)) {
      setError("Enter a whole number from 1 to 100, or leave it empty for unlimited.");
      return;
    }
    setError(null);
    setBusy(true);
    try {
      await onSave(parsed);
      setSaved(parsed);
      setStatus(parsed === null ? "Saved: unlimited attempts." : `Saved: ${parsed} ${parsed === 1 ? "attempt" : "attempts"} per learner.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Couldn't save. Try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className={styles.limit}>
      <label htmlFor={id} className={styles.label}>
        Attempts allowed
      </label>
      <div className={styles.row}>
        <input
          id={id}
          type="number"
          min={1}
          max={100}
          inputMode="numeric"
          placeholder="Unlimited"
          value={text}
          onChange={(e) => {
            setText(e.target.value);
            setStatus(null);
          }}
          onKeyDown={(e) => {
            if (e.key === "Enter" && changed && !busy) save();
          }}
          aria-invalid={!!error}
          aria-describedby={`${id}-help`}
          className={styles.input}
        />
        <Button size="sm" onClick={save} disabled={!changed || busy}>
          {busy ? "Saving…" : "Save"}
        </Button>
      </div>
      <p id={`${id}-help`} className={error ? styles.error : styles.hint} aria-live="polite">
        {error ?? status ?? "Per learner. Leave empty for unlimited."}
      </p>
    </div>
  );
}
