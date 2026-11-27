"use client";

import { useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { useInstall, type Platform } from "@/lib/install";
import { IconCheck, IconClose } from "./Icons";

/** Phone-with-arrow icon for "Download app". */
function IconDownload({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2}
         strokeLinecap="round" strokeLinejoin="round" aria-hidden>
      <rect x="6" y="2" width="12" height="20" rx="3" />
      <path d="M12 7v7M9 11l3 3 3-3M10 18h4" />
    </svg>
  );
}

/**
 * The "Download app" button. One tap installs MiniPay where the browser allows it (Android, desktop
 * Chrome/Edge); otherwise (iPhone, Firefox, Safari on Mac) it opens clear step-by-step instructions.
 * Hidden when the app is already installed and open.
 */
export function DownloadAppButton({ className = "btn lime", label = "Download app", compact = false }: {
  className?: string;
  label?: string;
  compact?: boolean;
}) {
  const install = useInstall();
  const [help, setHelp] = useState(false);

  if (!install.ready || install.installed) return null;

  async function onClick() {
    if (install.canPrompt) {
      const accepted = await install.prompt();
      if (!accepted) setHelp(true);
    } else {
      setHelp(true);
    }
  }

  return (
    <>
      <motion.button type="button" className={className} onClick={onClick} whileTap={{ scale: 0.95 }}
                     aria-label={compact ? label : undefined} title={label}>
        <IconDownload size={compact ? 19 : 18} />
        {!compact && <span>{label}</span>}
      </motion.button>
      <AnimatePresence>
        {help && <InstallHelp platform={install.platform} onClose={() => setHelp(false)} />}
      </AnimatePresence>
    </>
  );
}

const STEPS: Record<Platform, { title: string; steps: string[] }> = {
  ios: {
    title: "iPhone or iPad (Safari)",
    steps: [
      "Open minipay.loopingbinary.com in Safari.",
      "Tap the Share button (the square with an arrow pointing up) at the bottom of the screen.",
      "Scroll down and tap “Add to Home Screen”, then “Add”.",
      "Open MiniPay from your home screen: it runs full screen, like an app.",
    ],
  },
  android: {
    title: "Android (Chrome)",
    steps: [
      "Open minipay.loopingbinary.com in Chrome.",
      "Tap the ⋮ menu at the top right.",
      "Tap “Install app” (or “Add to Home screen”), then “Install”.",
      "MiniPay appears with your other apps.",
    ],
  },
  desktop: {
    title: "Computer (Chrome or Edge)",
    steps: [
      "Open minipay.loopingbinary.com in Chrome or Edge.",
      "Click the install icon at the right end of the address bar (a screen with a down arrow), or open the ⋮ menu and choose “Install MiniPay”.",
      "Click “Install”. MiniPay opens in its own window and appears in your apps.",
    ],
  },
};

function InstallHelp({ platform, onClose }: { platform: Platform; onClose: () => void }) {
  const order: Platform[] = [platform, ...(["ios", "android", "desktop"] as Platform[]).filter((p) => p !== platform)];
  return (
    <motion.div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}
                initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
      <motion.div className="sheet" role="dialog" aria-modal="true" aria-label="Install MiniPay"
                  initial={{ y: "100%" }} animate={{ y: 0 }} exit={{ y: "100%" }}
                  transition={{ type: "spring", stiffness: 340, damping: 34 }}>
        <div className="grabber" />
        <div className="sheet-head">
          <span style={{ width: 40 }} />
          <h3>Download MiniPay</h3>
          <button className="icon-btn" onClick={onClose} aria-label="Close"><IconClose /></button>
        </div>
        <p className="hint" style={{ marginTop: 0, fontSize: 14 }}>
          MiniPay installs straight from your browser: no app store needed, and it updates itself.
        </p>
        {order.map((p, i) => (
          <details key={p} className="install-steps" open={i === 0}>
            <summary>{STEPS[p].title}{i === 0 && <span className="pill PAID" style={{ marginLeft: 8 }}>your device</span>}</summary>
            <ol>
              {STEPS[p].steps.map((s) => <li key={s}>{s}</li>)}
            </ol>
          </details>
        ))}
        <button className="btn" style={{ marginTop: 14 }} onClick={onClose}><IconCheck size={18} /> Got it</button>
      </motion.div>
    </motion.div>
  );
}
