"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { homePathFor, useAuth } from "@/hooks/useAuth";
import { Avatar } from "@/components/atoms/Avatar/Avatar";
import { NotificationBell } from "@/components/organisms/NotificationBell/NotificationBell";
import type { Role } from "@/features/types/api.types";
import styles from "./AppTopNav.module.css";

/*
 * ORGANISM: AppTopNav — the dark bar across the top of every page.
 * The links depend on the logged-in user's role (RBAC): learners, trainers
 * and admins each see their own menu.
 */
const linksByRole: Record<Role, { href: string; label: string }[]> = {
  LEARNER: [
    { href: "/learner", label: "My Learning" },
    { href: "/courses", label: "Browse Courses" },
    { href: "/inbox", label: "Inbox" },
  ],
  TRAINER: [
    { href: "/trainer", label: "My Courses" },
    { href: "/courses/create", label: "New Course" },
    { href: "/courses", label: "Catalogue" },
    { href: "/inbox", label: "Inbox" },
  ],
  ADMIN: [
    { href: "/admin", label: "Dashboard" },
    { href: "/admin/users", label: "Users" },
    { href: "/admin/courses", label: "Courses" },
    { href: "/admin/reviews", label: "Reviews" },
    { href: "/inbox", label: "Inbox" },
  ],
};

function mainRole(roles: Role[]): Role {
  return roles.includes("ADMIN") ? "ADMIN" : roles.includes("TRAINER") ? "TRAINER" : "LEARNER";
}

function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]!.toUpperCase())
    .join("");
}

export function AppTopNav() {
  const { user, logout } = useAuth();
  const pathname = usePathname();
  const role = user ? mainRole(user.roles) : null;

  return (
    <header className={styles.nav}>
      <Link href={homePathFor(user)} className={styles.brand}>
        <span className={styles.logo}>L</span>
        LMS
      </Link>

      {user && role ? (
        <nav className={styles.links} aria-label="Main">
          {linksByRole[role].map((link) => (
            <Link
              key={link.href}
              href={link.href}
              aria-current={pathname === link.href ? "page" : undefined}
              className={styles.link}
            >
              {link.label}
            </Link>
          ))}

          <NotificationBell />

          <div className={styles.user}>
            <Avatar initials={initials(user.fullName)} />
            <span className={styles.userText}>
              <span className={styles.userName}>{user.fullName}</span>
              <span className={styles.userRole}>{role.toLowerCase()}</span>
            </span>
            <button type="button" className={styles.logout} onClick={logout}>
              Log out
            </button>
          </div>
        </nav>
      ) : (
        <nav className={styles.links}>
          <Link href="/" className={styles.link}>
            Log in
          </Link>
        </nav>
      )}
    </header>
  );
}
