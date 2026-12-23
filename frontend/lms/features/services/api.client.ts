import type { ApiErrorBody } from "@/features/types/api.types";

/*
 * API CLIENT — every call to the Spring Boot API goes through apiFetch().
 * It adds the login token, turns JSON into objects, and turns error
 * responses into an ApiError you can show to the user.
 * The browser calls /api/v1/...; next.config.ts forwards it to the backend.
 */

export const API_BASE = "/api/v1";
const TOKEN_KEY = "lms.token";
const REFRESH_KEY = "lms.refresh";

export class ApiError extends Error {
  status: number;
  fieldErrors: Record<string, string>;

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

// ---------- token storage (localStorage, so a refresh keeps you logged in) ----------
export function getToken(): string | null {
  return typeof window === "undefined" ? null : window.localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string | null, refreshToken?: string) {
  if (typeof window === "undefined") return;
  if (token) window.localStorage.setItem(TOKEN_KEY, token);
  else window.localStorage.removeItem(TOKEN_KEY);
  if (refreshToken) window.localStorage.setItem(REFRESH_KEY, refreshToken);
  else if (!token) window.localStorage.removeItem(REFRESH_KEY);
}

let renewing: Promise<boolean> | null = null;
function renewToken(): Promise<boolean> {
  const refreshToken = typeof window === "undefined" ? null : window.localStorage.getItem(REFRESH_KEY);
  if (!refreshToken) return Promise.resolve(false);
  renewing ??= fetch(API_BASE + "/auth/refresh", {
    method: "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ refreshToken }),
  })
    .then(async (response) => {
      if (!response.ok) return false;
      const body = (await response.json()) as { accessToken: string; refreshToken: string };
      setToken(body.accessToken, body.refreshToken);
      return true;
    })
    .catch(() => false)
    .finally(() => {
      renewing = null;
    });
  return renewing;
}

// Called when the API says the token is missing/expired (401). AuthProvider sets it.
let onUnauthorized: (() => void) | null = null;
export function setUnauthorizedHandler(handler: (() => void) | null) {
  onUnauthorized = handler;
}

type Query = Record<string, string | number | boolean | null | undefined>;

export function withQuery(path: string, query?: Query): string {
  if (!query) return path;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== "") params.set(key, String(value));
  }
  const qs = params.toString();
  return qs ? `${path}?${qs}` : path;
}

export async function apiFetch<T>(path: string, options: { method?: string; body?: unknown; query?: Query } = {}, retried = false): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" };
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (options.body !== undefined) headers["Content-Type"] = "application/json";

  let response: Response;
  try {
    response = await fetch(API_BASE + withQuery(path, options.query), {
      method: options.method ?? "GET",
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    });
  } catch {
    throw new ApiError(0, "Can't reach the server. Is the backend running?");
  }

  if (response.status === 204) return undefined as T;

  const text = await response.text();
  const data = text ? safeJson(text) : null;

  if (!response.ok) {
    const body = data as Partial<ApiErrorBody> | null;
    if (response.status === 401 && token && !retried && !path.startsWith("/auth/") && (await renewToken())) {
      return apiFetch<T>(path, options, true);
    }
    if (response.status === 401 && token && onUnauthorized) onUnauthorized();
    const fieldErrors = Object.fromEntries((body?.fieldErrors ?? []).map((f) => [f.field, f.message]));
    const fallback = response.status === 429 ? "Too many attempts, try again in a minute" : `Request failed (${response.status})`;
    throw new ApiError(response.status, body?.message ?? fallback, fieldErrors);
  }
  return data as T;
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

export const SETTING_UP = "Still setting things up, try again in a few seconds";

export async function retryOnceIfForbidden<T>(call: () => Promise<T>, onWait: (text: string) => void): Promise<T> {
  try {
    return await call();
  } catch (err) {
    if (!(err instanceof ApiError) || err.status !== 403) throw err;
    onWait(SETTING_UP);
    await new Promise((resolve) => setTimeout(resolve, 5_000));
    return call();
  }
}

/** A friendly message for any error thrown by apiFetch (or anything else). */
export function errorMessage(err: unknown): string {
  if (err instanceof ApiError) return err.message;
  if (err instanceof Error) return err.message;
  return "Something went wrong.";
}
