"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { setToken, getToken, setUnauthorizedHandler } from "@/features/services/api.client";
import { fetchMe, login as apiLogin } from "@/features/services/auth.service";
import type { Role, UserProfile } from "@/features/types/api.types";

/*
 * AUTH — who is logged in, shared with every page through React context.
 * The JWT from /auth/login is kept in localStorage (see api.client.ts), so a
 * page refresh keeps you logged in. The backend still checks every request.
 */

type AuthState = {
  user: UserProfile | null;
  ready: boolean; // false while we check a saved token on first load
  login: (email: string, password: string) => Promise<UserProfile>;
  logout: () => void;
  refresh: () => Promise<void>;
  hasRole: (role: Role) => boolean;
};

const AuthContext = createContext<AuthState | null>(null);

/** Where each role lands after logging in. */
export function homePathFor(user: Pick<UserProfile, "roles"> | null): string {
  if (!user) return "/";
  if (user.roles.includes("ADMIN")) return "/admin";
  if (user.roles.includes("TRAINER")) return "/trainer";
  return "/learner";
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [ready, setReady] = useState(false);

  // A full page load (not client-side navigation) so nothing from the previous user stays in memory:
  // Next.js keeps recently visited pages alive in the background, with their data.
  const logout = useCallback(() => {
    setToken(null);
    window.location.assign("/");
  }, []);

  const refresh = useCallback(async () => {
    if (!getToken()) {
      setUser(null);
      return;
    }
    try {
      setUser(await fetchMe());
    } catch {
      setToken(null);
      setUser(null);
    }
  }, []);

  // On first load: if a token was saved, find out who it belongs to.
  useEffect(() => {
    let cancelled = false;
    const saved = getToken();
    (saved ? fetchMe() : Promise.resolve(null))
      .then(
        (me) => !cancelled && setUser(me),
        () => setToken(null), // the saved token is no longer valid
      )
      .finally(() => !cancelled && setReady(true));
    return () => {
      cancelled = true;
    };
  }, []);

  // If the API ever says our token is no longer valid, log out.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      setToken(null);
      window.location.assign("/?expired=1");
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const res = await apiLogin(email, password);
    setToken(res.accessToken, res.refreshToken);
    const me = await fetchMe();
    setUser(me);
    return me;
  }, []);

  const value = useMemo<AuthState>(
    () => ({ user, ready, login, logout, refresh, hasRole: (role) => !!user?.roles.includes(role) }),
    [user, ready, login, logout, refresh],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside <AuthProvider>");
  return ctx;
}
