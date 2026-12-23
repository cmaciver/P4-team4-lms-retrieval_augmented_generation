"use client";

import { useState } from "react";
import type { Role } from "@/features/types/api.types";
import { register } from "@/features/services/auth.service";
import { errorMessage } from "@/features/services/api.client";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./UserCreateForm.module.css";

/* ORGANISM: UserCreateForm (M1) — an admin creates a learner, trainer or admin account. */
export function UserCreateForm({ onCreated }: { onCreated: (email: string) => void }) {
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState<Role>("TRAINER");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!fullName.trim() || !/^\S+@\S+\.\S+$/.test(email.trim()) || password.length < 8) {
      setError("Enter a name, a valid email and a password of at least 8 characters.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await register({ fullName: fullName.trim(), email: email.trim(), password, requestedRole: role });
      onCreated(email.trim());
      setFullName("");
      setEmail("");
      setPassword("");
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      {error && <Alert tone="error">{error}</Alert>}
      <div className={styles.grid}>
        <FormField label="Full name" htmlFor="new-name" required>
          <input id="new-name" type="text" value={fullName} onChange={(e) => setFullName(e.target.value)} />
        </FormField>
        <FormField label="Email" htmlFor="new-email" required>
          <input id="new-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} />
        </FormField>
        <FormField label="Temporary password" htmlFor="new-password" required>
          <input id="new-password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} />
        </FormField>
        <FormField label="Role" htmlFor="new-role">
          <select id="new-role" value={role} onChange={(e) => setRole(e.target.value as Role)}>
            <option value="LEARNER">Learner</option>
            <option value="TRAINER">Trainer</option>
            <option value="ADMIN">Admin</option>
          </select>
        </FormField>
      </div>
      <div>
        <Button type="submit" variant="primary" disabled={busy}>
          {busy ? "Creating…" : "Create account"}
        </Button>
      </div>
    </form>
  );
}
