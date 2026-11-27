"use client";

import { useCallback, useEffect, useState } from "react";
import { api, avatarTone, errorMessage, initials, money, type AdminUser } from "@/lib/api";
import { IconSearch } from "../../components/Icons";

export default function AdminUsersPage() {
  const [q, setQ] = useState("");
  const [rows, setRows] = useState<AdminUser[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<string | null>(null);

  const load = useCallback(async (query: string) => {
    try {
      setRows(await api.adminUsers(query));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);

  // Search as you type, but wait 250ms after the last key so we don't call the API on every keystroke.
  useEffect(() => {
    const t = setTimeout(() => load(q), 250);
    return () => clearTimeout(t);
  }, [q, load]);

  async function toggle(u: AdminUser) {
    if (!u.frozen && !confirm(`Freeze ${u.fullName}? They won't be able to move any money until unfrozen.`)) return;
    setBusy(u.id);
    try {
      const updated = await api.adminFreeze(u.id, !u.frozen);
      setRows((r) => r?.map((x) => (x.id === u.id ? updated : x)) ?? null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(null);
    }
  }

  return (
    <>
      <header className="admin-head">
        <div><h1>Users</h1><p className="muted">Search, check balances, freeze or unfreeze accounts.</p></div>
        <label className="admin-search">
          <IconSearch size={18} />
          <span className="sr-only">Search users</span>
          <input className="input" placeholder="Name, email or phone" value={q} onChange={(e) => setQ(e.target.value)} />
        </label>
      </header>
      {error && <div className="error" style={{ marginBottom: 14 }}>{error}</div>}
      <section className="panel table-wrap">
        {!rows ? <div className="empty">Loading…</div> : rows.length === 0 ? <div className="empty">No users found.</div> : (
          <table className="data-table admin-table">
            <thead>
              <tr><th>User</th><th>Phone</th><th>Status</th><th>Balance</th><th>Joined</th><th aria-label="Actions" /></tr>
            </thead>
            <tbody>
              {rows.map((u) => (
                <tr key={u.id}>
                  <td>
                    <div className="cell-user">
                      <span className={`avatar sm ${avatarTone(u.fullName)}`}>{initials(u.fullName)}</span>
                      <div><b>{u.fullName}</b><small>{u.email}</small></div>
                    </div>
                  </td>
                  <td className="num">{u.phone}</td>
                  <td>
                    {u.role === "ADMIN" && <span className="pill PAID">admin</span>}{" "}
                    {u.frozen ? <span className="pill FROZEN">frozen</span>
                      : u.emailVerified ? <span className="pill PAID">active</span> : <span className="pill PENDING">unverified</span>}
                  </td>
                  <td className="num">{u.currency ? money(u.balance, u.currency) : "—"}</td>
                  <td className="muted">{new Date(u.createdAt).toLocaleDateString()}</td>
                  <td>
                    {u.role !== "ADMIN" && (
                      <button className={`btn small ${u.frozen ? "lime" : "danger"}`} disabled={busy === u.id} onClick={() => toggle(u)}>
                        {u.frozen ? "Unfreeze" : "Freeze"}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </>
  );
}
