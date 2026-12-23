"use client";

import { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { homePathFor, useAuth } from "@/hooks/useAuth";
import { errorMessage } from "@/features/services/api.client";
import { FormField } from "@/components/molecules/FormField/FormField";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./UserLoginForm.module.css";

/*
 * ORGANISM: UserLoginForm (M1) — email + password -> JWT.
 * After logging in, each role goes to its own home page
 * (or back to the page that sent you here, if there was one).
 */
const DEMO_ACCOUNTS = [
  { email: "learner@lms.dev", label: "Learner" },
  { email: "trainer@lms.dev", label: "Trainer" },
  { email: "admin@lms.dev", label: "Admin" },
];

export function UserLoginForm() {
  const { login, user, ready } = useAuth();
  const router = useRouter();
  const params = useSearchParams();
  const requested = params.get("next");
  const next = requested && /^\/(?![/\\])/.test(requested) ? requested : null;
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  // Already logged in? Go straight home.
  useEffect(() => {
    if (ready && user) router.replace(next ?? homePathFor(user));
  }, [ready, user, next, router]);

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!email.trim() || !password) {
      setError("Enter your email and password.");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const me = await login(email.trim(), password);
      router.replace(next ?? homePathFor(me));
    } catch (err) {
      setError(errorMessage(err));
      setBusy(false);
    }
  }

  return (
    <form className={styles.form} onSubmit={handleSubmit} noValidate>
      {params.get("expired") && <Alert tone="warning">Your session ended. Please log in again.</Alert>}
      {error && <Alert tone="error">{error}</Alert>}

      <FormField label="Email" htmlFor="email" required>
        <input id="email" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
      </FormField>
      <FormField label="Password" htmlFor="password" required>
        <input
          id="password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
      </FormField>

      <Button type="submit" variant="primary" fullWidth disabled={busy}>
        {busy ? "Logging in…" : "Log in"}
      </Button>

      {process.env.NODE_ENV !== "production" && (
        <div className={styles.demo}>
          <p className={styles.demoTitle}>Demo accounts (password: Password123!)</p>
          <div className={styles.demoButtons}>
            {DEMO_ACCOUNTS.map((a) => (
              <button
                key={a.email}
                type="button"
                className={styles.demoButton}
                onClick={() => {
                  setEmail(a.email);
                  setPassword("Password123!");
                }}
              >
                {a.label}
              </button>
            ))}
          </div>
        </div>
      )}
    </form>
  );
}
