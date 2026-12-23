import { apiFetch } from "./api.client";
import type { LoginResponse, RegisterRequest, UserProfile } from "@/features/types/api.types";

// M1 - Identity: log in, sign up, and the logged-in user's profile.

export const login = (email: string, password: string) =>
  apiFetch<LoginResponse>("/auth/login", { method: "POST", body: { email, password } });

export const register = (req: RegisterRequest) =>
  apiFetch<UserProfile>("/auth/register", { method: "POST", body: req });

export const fetchMe = () => apiFetch<UserProfile>("/users/me");

export const updateMe = (changes: { fullName?: string; email?: string }) =>
  apiFetch<UserProfile>("/users/me", { method: "PUT", body: changes });

export const changePassword = (currentPassword: string, newPassword: string) =>
  apiFetch<void>("/users/me/password", { method: "PATCH", body: { currentPassword, newPassword } });
