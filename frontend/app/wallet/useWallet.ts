"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { ApiError, api, endSession, errorMessage, type Activity, type Me, type MoneyRequest } from "@/lib/api";

/**
 * Loads the signed-in user's wallet, activity and requests, and refreshes them every 8 seconds
 * so money or requests from other people appear without a reload. Not signed in -> /login.
 */
export function useWallet() {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [activity, setActivity] = useState<Activity[]>([]);
  const [requests, setRequests] = useState<MoneyRequest[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [m, a, r] = await Promise.all([api.me(), api.activity(50), api.requests()]);
      setMe(m);
      setActivity(a);
      setRequests(r);
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) await endSession(router.replace);
      else setError(errorMessage(e));
    }
  }, [router]);

  useEffect(() => {
    load();
    const t = setInterval(() => {
      if (document.visibilityState === "visible") load();
    }, 8000);
    return () => clearInterval(t);
  }, [load]);

  return { me, activity, requests, error, setError, load };
}

/** "Hide balance" preference, remembered on this device only. */
export function useHiddenBalance(): [boolean, () => void] {
  const [hidden, setHidden] = useState(false);
  useEffect(() => {
    try {
      setHidden(localStorage.getItem("mp_hide_balance") === "1");
    } catch {
      // storage blocked: keep default
    }
  }, []);
  const toggle = () =>
    setHidden((h) => {
      try {
        localStorage.setItem("mp_hide_balance", h ? "0" : "1");
      } catch {
        // ignore
      }
      return !h;
    });
  return [hidden, toggle];
}
