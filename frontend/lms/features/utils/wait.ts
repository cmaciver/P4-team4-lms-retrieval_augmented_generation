import { ApiError } from "@/features/services/api.client";

/*
 * WAITING FOR OTHER SERVICES
 * --------------------------
 * Each service keeps its own data and hears about changes through messages, so something you just
 * created in one service can take a moment to exist in another.
 */

export const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

/**
 * Keeps asking while the answer is "404 not found", for up to timeoutMs. Any other error is thrown
 * straight away. Only use it for something you know exists: a wrong id would just fail slowly.
 */
export async function retryWhileNotFound<T>(load: () => Promise<T>, onWaiting?: () => void, timeoutMs = 10_000, everyMs = 1_000): Promise<T> {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      return await load();
    } catch (err) {
      if (!(err instanceof ApiError) || err.status !== 404 || Date.now() >= deadline) throw err;
    }
    onWaiting?.();
    await sleep(everyMs);
  }
}
