"use client";

import { useState } from "react";
import { assignRole, fetchUsers, removeRole, setUserActive } from "@/features/services/user.service";
import { errorMessage } from "@/features/services/api.client";
import type { Role, UserSummary } from "@/features/types/api.types";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { UserTable } from "@/components/organisms/UserTable/UserTable";
import { UserCreateForm } from "@/components/organisms/UserCreateForm/UserCreateForm";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/* PAGE: /admin/users — accounts, roles (RBAC) and active status (M1). */
export default function AdminUsersPage() {
  return (
    <AppLayout roles={["ADMIN"]}>
      <AdminUsers />
    </AppLayout>
  );
}

function AdminUsers() {
  const { user } = useAuth();
  const [role, setRole] = useState<Role | "">("");
  const [active, setActive] = useState<"" | "true" | "false">("");
  const [page, setPage] = useState(0);
  const [showCreate, setShowCreate] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [message, setMessage] = useState<{ tone: "success" | "error"; text: string } | null>(null);
  const users = useApi(
    () => fetchUsers({ role: role || undefined, isActive: active === "" ? undefined : active === "true", page }),
    [role, active, page],
  );

  async function run(target: UserSummary, action: () => Promise<unknown>, success: string) {
    setBusyId(target.userId);
    setMessage(null);
    try {
      await action();
      setMessage({ tone: "success", text: success });
      users.reload();
    } catch (err) {
      setMessage({ tone: "error", text: errorMessage(err) });
    } finally {
      setBusyId(null);
    }
  }

  return (
    <>
      <PageHeader
        title="Users"
        subtitle="Learners sign themselves up. Create trainer and admin accounts here, and manage roles."
        actions={
          <Button variant="primary" onClick={() => setShowCreate((s) => !s)}>
            {showCreate ? "Close" : "Create account"}
          </Button>
        }
      />
      {showCreate && (
        <section className={styles.card}>
          <UserCreateForm
            onCreated={(email) => {
              setMessage({ tone: "success", text: `Account created for ${email}.` });
              setShowCreate(false);
              users.reload();
            }}
          />
        </section>
      )}
      {message && <Alert tone={message.tone}>{message.text}</Alert>}

      <div className={styles.filters}>
        <select className={styles.select} aria-label="Filter by role" value={role} onChange={(e) => { setRole(e.target.value as Role | ""); setPage(0); }}>
          <option value="">All roles</option>
          <option value="LEARNER">Learners</option>
          <option value="TRAINER">Trainers</option>
          <option value="ADMIN">Admins</option>
        </select>
        <select className={styles.select} aria-label="Filter by status" value={active} onChange={(e) => { setActive(e.target.value as "" | "true" | "false"); setPage(0); }}>
          <option value="">Any status</option>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </select>
        {users.data && <span className={styles.count}>{users.data.totalElements} users</span>}
      </div>

      <PageStatus loading={users.loading && !users.data} error={users.error} onRetry={users.reload} />
      {users.data && (
        <UserTable
          users={users.data.content}
          currentUserId={user?.userId}
          busyId={busyId}
          onAddRole={(u, r) => run(u, () => assignRole(u.userId, r), `${u.fullName} is now also a ${r.toLowerCase()}.`)}
          onRemoveRole={(u, r) => run(u, () => removeRole(u.userId, r), `${u.fullName} is no longer a ${r.toLowerCase()}.`)}
          onToggleActive={(u) =>
            run(u, () => setUserActive(u.userId, !u.isActive), `${u.fullName} was ${u.isActive ? "deactivated" : "activated"}.`)
          }
        />
      )}
      {users.data && users.data.totalPages > 1 && (
        <nav className={styles.filters} aria-label="User pages">
          <Button size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous
          </Button>
          <span className={styles.count}>
            Page {page + 1} of {users.data.totalPages}
          </span>
          <Button size="sm" disabled={page + 1 >= users.data.totalPages} onClick={() => setPage(page + 1)}>
            Next
          </Button>
        </nav>
      )}
    </>
  );
}
