"use client";

import { useEffect } from "react";

/**
 * Registers the service worker in production builds only (in `next dev` it would cache hot-reload
 * files and make development confusing). Test it with: npm run build && npm start.
 */
export function PwaRegister() {
  useEffect(() => {
    if (process.env.NODE_ENV !== "production" || !("serviceWorker" in navigator)) return;
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => {});
  }, []);
  return null;
}
