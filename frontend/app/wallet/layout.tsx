"use client";

import { useEffect, useState } from "react";
import { api, type Me } from "@/lib/api";
import { AppLock } from "../components/AppLock";
import { BottomNav } from "../components/BottomNav";

/**
 * Wraps every /wallet page. A layout stays mounted while the user moves between /wallet and
 * /wallet/stats, so (1) the app lock isn't re-triggered by in-app navigation, only by leaving the app,
 * and (2) the bottom nav stays put and its active highlight can slide between tabs.
 */
export default function WalletLayout({ children }: { children: React.ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  useEffect(() => {
    api.me().then(setMe).catch(() => {}); // a 401 is handled by the page itself (redirect to login)
  }, []);
  return (
    <>
      {children}
      {me && <BottomNav />}
      {me && <AppLock me={me} />}
    </>
  );
}
