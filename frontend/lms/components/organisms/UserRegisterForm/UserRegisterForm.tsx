"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { useAuth } from "@/hooks/useAuth";
import { ApiError, errorMessage } from "@/features/services/api.client";
import { register } from "@/features/services/auth.service";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./UserRegisterForm.module.css";

/*
 * ORGANISM: UserRegisterForm (M1) — sign up as a LEARNER.
 * (Trainer and admin accounts are created by an admin: see /admin/users.)
 * After signing up you're logged in straight away.
 */
type Errors = Partial<Record<"fullName" | "email" | "password" | "confirm", string>>;

export function validateRegistration(v: { fullName: string; email: string; password: string; confirm: string }): Errors {
  const errors: Errors = {};
  if (!v.fullName.trim()) errors.fullName = "Enter your name.";
  if (!/^\S+@\S+\.\S+$/.test(v.email.trim())) errors.email = "Enter a valid email address.";
  if (v.password.length < 8) errors.password = "Use at least 8 characters.";
  if (v.confirm !== v.password) errors.confirm = "The passwords don't match.";
  return errors;
}

export function UserRegisterForm() {
  const router = useRouter();
  const { login } = useAuth();
  const [values, setValues] = useState({ fullName: "", email: "", password: "", confirm: "" });
  const [errors, setErrors] = useState<Errors>({});
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const set = (field: keyof typeof values) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setValues((v) => ({ ...v, [field]: e.target.value }));

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const found = validateRegistration(values);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    setBusy(true);
    setError(null);
    try {
      await register({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
        requestedRole: "LEARNER",
      });
      await login(values.email.trim(), values.password);
      router.replace("/learner");
    } catch (err) {
      if (err instanceof ApiError && Object.keys(err.fieldErrors).length) setErrors(err.fieldErrors as Errors);
      setError(errorMessage(err));
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      {error && <Alert tone="error">{error}</Alert>}
      <FormField label="Full name" htmlFor="fullName" required error={errors.fullName}>
        <input id="fullName" type="text" autoComplete="name" value={values.fullName} onChange={set("fullName")} />
      </FormField>
      <FormField label="Email" htmlFor="email" required error={errors.email}>
        <input id="email" type="email" autoComplete="email" value={values.email} onChange={set("email")} />
      </FormField>
      <FormField label="Password" htmlFor="password" required error={errors.password} hint="At least 8 characters.">
        <input id="password" type="password" autoComplete="new-password" value={values.password} onChange={set("password")} />
      </FormField>
      <FormField label="Repeat password" htmlFor="confirm" required error={errors.confirm}>
        <input id="confirm" type="password" autoComplete="new-password" value={values.confirm} onChange={set("confirm")} />
      </FormField>
      <Button type="submit" variant="primary" fullWidth disabled={busy}>
        {busy ? "Creating account…" : "Create account"}
      </Button>
    </form>
  );
}
