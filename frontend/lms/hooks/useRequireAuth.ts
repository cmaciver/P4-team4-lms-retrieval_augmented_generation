"use client";

import { useEffect } from "react";
import { usePathname, useRouter } from "next/navigation";
import { homePathFor, useAuth } from "@/hooks/useAuth";
import type { Role } from "@/features/types/api.types";

/*
 * useRequireAuth — page guard used by the templates.
 * Not logged in -> back to the login page (and come back here afterwards).
 * Logged in with the wrong role -> to your own home page.
 * The backend enforces the same rules; this just keeps people out of pages they can't use.
 */
export function useRequireAuth(roles?: Role[]) {
  const { user, ready } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const roleOk = !!user && (!roles || roles.some((r) => user.roles.includes(r)));

  useEffect(() => {
    if (!ready) return;
    if (!user) router.replace(`/?next=${encodeURIComponent(pathname)}`);
    else if (!roleOk) router.replace(homePathFor(user));
  }, [ready, user, roleOk, router, pathname]);

  return { user, allowed: ready && roleOk };
}
