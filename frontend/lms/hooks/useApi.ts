"use client";

import { useCallback, useEffect, useState } from "react";
import { errorMessage } from "@/features/services/api.client";

/*
 * useApi — load something from the API when a page opens.
 *   const { data, loading, error, reload } = useApi(() => fetchCourse(id), [id]);
 * `reload()` fetches again (e.g. after you change something).
 * `deps` works like useEffect's list: when a value in it changes, it loads again.
 */
type State<T> = { data: T | null; error: string | null; loading: boolean };

export function useApi<T>(loader: () => Promise<T>, deps: unknown[] = []) {
  const [state, setState] = useState<State<T>>({ data: null, error: null, loading: true });
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let cancelled = false; // ignore a slow answer if the page has moved on
    loader().then(
      (data) => !cancelled && setState({ data, error: null, loading: false }),
      (err) => !cancelled && setState((s) => ({ ...s, error: errorMessage(err), loading: false })),
    );
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, version]);

  const reload = useCallback(() => {
    setState((s) => ({ ...s, loading: true }));
    setVersion((v) => v + 1);
  }, []);

  const setData = useCallback((data: T) => setState((s) => ({ ...s, data })), []);

  return { ...state, reload, setData };
}
