"use client";

import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { IconClose, IconPlus } from "./Icons";

type InstallEvent = Event & { prompt: () => Promise<void>; userChoice: Promise<{ outcome: string }> };

/**
 * "Install MiniPay" banner. Chrome/Android fire `beforeinstallprompt` when the app is installable;
 * we keep the event and show our own button. iPhones have no such event, so we show the
 * "Share -> Add to Home Screen" tip instead. Hidden once installed or dismissed.
 */
export function InstallButton() {
  const [event, setEvent] = useState<InstallEvent | null>(null);
  const [ios, setIos] = useState(false);
  const [hidden, setHidden] = useState(true);

  useEffect(() => {
    const standalone = window.matchMedia("(display-mode: standalone)").matches
      || (navigator as unknown as { standalone?: boolean }).standalone;
    let dismissed = false;
    try { dismissed = localStorage.getItem("mp_install_dismissed") === "1"; } catch { /* ignore */ }
    if (standalone || dismissed) return;
    const onPrompt = (e: Event) => { e.preventDefault(); setEvent(e as InstallEvent); setHidden(false); };
    window.addEventListener("beforeinstallprompt", onPrompt);
    if (/iphone|ipad|ipod/i.test(navigator.userAgent)) { setIos(true); setHidden(false); }
    return () => window.removeEventListener("beforeinstallprompt", onPrompt);
  }, []);

  function dismiss() {
    setHidden(true);
    try { localStorage.setItem("mp_install_dismissed", "1"); } catch { /* ignore */ }
  }

  return (
    <AnimatePresence>
      {!hidden && (event || ios) && (
        <motion.div className="install" initial={{ opacity: 0, y: -10, height: 0 }} animate={{ opacity: 1, y: 0, height: "auto" }}
                    exit={{ opacity: 0, y: -10, height: 0 }} transition={{ type: "spring", stiffness: 300, damping: 28 }}>
          <span className="install-ic"><IconPlus size={16} /></span>
          <div className="row-main">
            <b>Install MiniPay</b>
            <small>{ios ? "Tap Share, then “Add to Home Screen”" : "Open it from your home screen like an app"}</small>
          </div>
          {event && (
            <button className="btn small lime" onClick={async () => { await event.prompt(); await event.userChoice; dismiss(); }}>
              Install
            </button>
          )}
          <button className="icon-btn plain" aria-label="Dismiss" onClick={dismiss}><IconClose size={16} /></button>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
