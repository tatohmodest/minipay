"use client";

import { useEffect, useState } from "react";
import { api, errorMessage, money, type AdminTx } from "@/lib/api";

const TYPES = ["ALL", "DEPOSIT", "WITHDRAWAL", "TRANSFER", "FEE"];

export default function AdminTransactionsPage() {
  const [type, setType] = useState("ALL");
  const [rows, setRows] = useState<AdminTx[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setRows(null);
    api.adminTransactions(type).then((r) => { setRows(r); setError(null); }).catch((e) => setError(errorMessage(e)));
  }, [type]);

  return (
    <>
      <header className="admin-head">
        <div><h1>Transactions</h1><p className="muted">The latest 100 movements. Every one is two ledger lines.</p></div>
        <div className="seg" role="tablist" aria-label="Type">
          {TYPES.map((t) => (
            <button key={t} role="tab" aria-selected={type === t} onClick={() => setType(t)}>
              {t === "ALL" ? "All" : t.charAt(0) + t.slice(1).toLowerCase()}
            </button>
          ))}
        </div>
      </header>
      {error && <div className="error" style={{ marginBottom: 14 }}>{error}</div>}
      <section className="panel table-wrap">
        {!rows ? <div className="empty">Loading…</div> : rows.length === 0 ? <div className="empty">No transactions yet.</div> : (
          <table className="data-table admin-table">
            <thead><tr><th>When</th><th>Type</th><th>From</th><th>To</th><th>Amount</th><th>Fee</th><th>Reference</th></tr></thead>
            <tbody>
              {rows.map((t) => (
                <tr key={t.id}>
                  <td className="muted">{new Date(t.createdAt).toLocaleString([], { dateStyle: "short", timeStyle: "short" })}</td>
                  <td><span className={`pill type-${t.type}`}>{t.type.toLowerCase()}</span></td>
                  <td>{t.from}</td>
                  <td>{t.to}</td>
                  <td className="num"><b>{money(t.amount, t.currency)}</b></td>
                  <td className="num">{t.fee > 0 ? money(t.fee, t.currency) : "—"}</td>
                  <td className="muted cell-ref" title={t.reference ?? ""}>{t.reference ?? "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </>
  );
}
