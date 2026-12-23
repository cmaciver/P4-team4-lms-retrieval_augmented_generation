import type { Role, UserSummary } from "@/features/types/api.types";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./UserTable.module.css";

/* ORGANISM: UserTable (M1) — every account, its roles and status, with admin actions. */
const ROLES: Role[] = ["LEARNER", "TRAINER", "ADMIN"];

type Props = {
  users: UserSummary[];
  currentUserId?: string;
  busyId?: string | null;
  onAddRole: (user: UserSummary, role: Role) => void;
  onRemoveRole: (user: UserSummary, role: Role) => void;
  onToggleActive: (user: UserSummary) => void;
};

export function UserTable({ users, currentUserId, busyId, onAddRole, onRemoveRole, onToggleActive }: Props) {
  return (
    <div className={styles.wrapper}>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>Name</th>
            <th>Email</th>
            <th>Roles</th>
            <th>Status</th>
            <th>Add role</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {users.map((u) => {
            const missing = ROLES.filter((r) => !u.roles.includes(r));
            const self = u.userId === currentUserId;
            return (
              <tr key={u.userId}>
                <td className={styles.name}>
                  {u.fullName}
                  {self && <span className={styles.you}> (you)</span>}
                </td>
                <td className={styles.muted}>{u.email}</td>
                <td>
                  <span className={styles.roles}>
                    {u.roles.map((r) => (
                      <span key={r} className={styles.role}>
                        <Badge tone={r === "ADMIN" ? "danger" : r === "TRAINER" ? "info" : "neutral"}>{r.toLowerCase()}</Badge>
                        {u.roles.length > 1 && !(self && r === "ADMIN") && (
                          <button
                            type="button"
                            className={styles.remove}
                            aria-label={`Remove the ${r.toLowerCase()} role from ${u.fullName}`}
                            title={`Remove ${r.toLowerCase()}`}
                            disabled={busyId === u.userId}
                            onClick={() => onRemoveRole(u, r)}
                          >
                            ×
                          </button>
                        )}
                      </span>
                    ))}
                  </span>
                </td>
                <td>{u.isActive ? <Badge tone="success">active</Badge> : <Badge tone="warning">inactive</Badge>}</td>
                <td>
                  {missing.length > 0 && (
                    <select
                      className={styles.select}
                      aria-label={`Add a role to ${u.fullName}`}
                      value=""
                      disabled={busyId === u.userId}
                      onChange={(e) => e.target.value && onAddRole(u, e.target.value as Role)}
                    >
                      <option value="">Add…</option>
                      {missing.map((r) => (
                        <option key={r} value={r}>
                          {r.toLowerCase()}
                        </option>
                      ))}
                    </select>
                  )}
                </td>
                <td>
                  {!self && (
                    <Button size="sm" variant={u.isActive ? "danger" : "success"} disabled={busyId === u.userId} onClick={() => (!u.isActive || window.confirm(`Deactivate ${u.fullName}? They will not be able to sign in.`)) && onToggleActive(u)}>
                      {u.isActive ? "Deactivate" : "Activate"}
                    </Button>
                  )}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
