"use client";

import { useEffect, useState } from "react";

/**
 * App installation ("Download app") state, shared by every install button.
 *
 * Chrome/Edge/Android fire `beforeinstallprompt` once, early, when the app is installable (HTTPS +
 * manifest + service worker). We keep that event here, at module level, so a button mounted later can
 * still use it. iPhones never fire it: there the button shows "Share -> Add to Home Screen" steps.
 */
type InstallEvent = Event & { prompt: () => Promise<void>; userChoice: Promise<{ outcome: string }> };

let deferred: InstallEvent | null = null;
let installedNow = false;
const listeners = new Set<() => void>();
const notify = () => listeners.forEach((l) => l());

if (typeof window !== "undefined") {
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();               // we show our own button instead of the browser's mini-banner
    deferred = e as InstallEvent;
    notify();
  });
  window.addEventListener("appinstalled", () => {
    deferred = null;
    installedNow = true;
    notify();
  });
}

export type Platform = "ios" | "android" | "desktop";

export function detectPlatform(): Platform {
  if (typeof navigator === "undefined") return "desktop";
  const ua = navigator.userAgent;
  // iPadOS reports itself as a Mac; touch support tells them apart.
  if (/iphone|ipad|ipod/i.test(ua) || (/macintosh/i.test(ua) && navigator.maxTouchPoints > 1)) return "ios";
  if (/android/i.test(ua)) return "android";
  return "desktop";
}

/** True when MiniPay is already running as the installed app. */
export function isStandalone(): boolean {
  if (typeof window === "undefined") return false;
  return window.matchMedia("(display-mode: standalone)").matches
    || (navigator as unknown as { standalone?: boolean }).standalone === true;
}

export function useInstall() {
  const [, rerender] = useState(0);
  const [mounted, setMounted] = useState(false);
  useEffect(() => {
    setMounted(true);
    const l = () => rerender((x) => x + 1);
    listeners.add(l);
    return () => { listeners.delete(l); };
  }, []);

  return {
    /** Only after mount, so the server-rendered HTML and the first client render match. */
    ready: mounted,
    installed: mounted && (installedNow || isStandalone()),
    canPrompt: mounted && deferred !== null,
    platform: mounted ? detectPlatform() : ("desktop" as Platform),
    /** Opens the browser's own install dialog. Returns true if the user accepted. */
    prompt: async () => {
      if (!deferred) return false;
      const e = deferred;
      deferred = null;
      await e.prompt();
      const { outcome } = await e.userChoice;
      notify();
      return outcome === "accepted";
    },
  };
}
