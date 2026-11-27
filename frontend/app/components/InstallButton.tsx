"use client";

import { useEffect, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { useInstall } from "@/lib/install";
import { DownloadAppButton } from "./DownloadApp";
import { IconClose, IconPlus } from "./Icons";

/**
 * Banner on the wallet home: "Install MiniPay". Shown until installed or dismissed; the button inside
 * installs directly when the browser allows it, otherwise shows the steps for this device.
 */
export function InstallButton() {
  const install = useInstall();
  const [dismissed, setDismissed] = useState(true);

  useEffect(() => {
    try { setDismissed(localStorage.getItem("mp_install_dismissed") === "1"); } catch { setDismissed(false); }
  }, []);

  function dismiss() {
    setDismissed(true);
    try { localStorage.setItem("mp_install_dismissed", "1"); } catch { /* ignore */ }
  }

  const show = install.ready && !install.installed && !dismissed;
  return (
    <AnimatePresence>
      {show && (
        <motion.div className="install" initial={{ opacity: 0, y: -10, height: 0 }} animate={{ opacity: 1, y: 0, height: "auto" }}
                    exit={{ opacity: 0, y: -10, height: 0 }} transition={{ type: "spring", stiffness: 300, damping: 28 }}>
          <span className="install-ic"><IconPlus size={16} /></span>
          <div className="row-main">
            <b>Install MiniPay</b>
            <small>{install.platform === "ios" ? "Add it to your home screen" : "Open it from your home screen like an app"}</small>
          </div>
          <DownloadAppButton className="btn small lime" label="Install" />
          <button className="icon-btn plain" aria-label="Dismiss" onClick={dismiss}><IconClose size={16} /></button>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
