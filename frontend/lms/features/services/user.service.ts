import { apiFetch } from "./api.client";
import type { PageResponse, Role, UserSummary } from "@/features/types/api.types";

// M1 - Admin user management.

export const fetchUsers = (query: { role?: Role; isActive?: boolean; page?: number; size?: number; sort?: string } = {}) =>
  apiFetch<PageResponse<UserSummary>>("/admin/users", { query: { size: 50, sort: "fullName,asc", ...query } });

export const assignRole = (userId: string, role: Role) =>
  apiFetch<UserSummary>(`/admin/users/${userId}/roles`, { method: "PATCH", body: { role } });

export const removeRole = (userId: string, role: Role) =>
  apiFetch<UserSummary>(`/admin/users/${userId}/roles/${role}`, { method: "DELETE" });

export const setUserActive = (userId: string, isActive: boolean) =>
  apiFetch<UserSummary>(`/admin/users/${userId}/status`, { method: "PATCH", body: { isActive } });
