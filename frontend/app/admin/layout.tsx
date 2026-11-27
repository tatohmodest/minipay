"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { ApiError, api, clearUnlocked, endSession, initials, type Me } from "@/lib/api";
import { IconChart, IconList, IconLogout, IconSparkle, IconUsersGroup, IconWallet } from "../components/Icons";

const NAV = [
  { href: "/admin", label: "Overview", icon: <IconChart size={18} /> },
  { href: "/admin/users", label: "Users", icon: <IconUsersGroup size={18} /> },
  { href: "/admin/transactions", label: "Transactions", icon: <IconList size={18} /> },
];

/** Admin shell: sidebar + guard. Non-admins are sent away (the API refuses them anyway with 403). */
export default function AdminLayout({ children }: { children: React.ReactNode }) {
  const router = useRouter();
  const path = usePathname();
  const [me, setMe] = useState<Me | null>(null);

  useEffect(() => {
    api.me()
      .then((m) => (m.role === "ADMIN" ? setMe(m) : router.replace("/wallet")))
      .catch((e) => { if (e instanceof ApiError && e.status === 401) void endSession(router.replace); });
  }, [router]);

  if (!me) return <div className="loading">Checking access…</div>;

  return (
    <div className="admin">
      <aside className="admin-side">
        <Link href="/admin" className="brand on-dark"><span className="brand-mark"><IconSparkle size={16} /></span>MiniPay <small>Admin</small></Link>
        <nav aria-label="Admin">
          {NAV.map((n) => (
            <Link key={n.href} href={n.href} aria-current={path === n.href ? "page" : undefined}>{n.icon}{n.label}</Link>
          ))}
          <Link href="/wallet"><IconWallet size={18} />Customer app</Link>
        </nav>
        <div className="admin-me">
          <span className="avatar sm c0">{initials(me.fullName)}</span>
          <div><b>{me.fullName}</b><small>{me.email}</small></div>
          <button className="icon-btn plain" aria-label="Sign out" title="Sign out"
                  onClick={async () => { clearUnlocked(); try { await api.logout(); } finally { router.replace("/login"); } }}>
            <IconLogout size={18} />
          </button>
        </div>
      </aside>
      <main className="admin-main">{children}</main>
    </div>
  );
}
