"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { AnimatePresence, motion } from "motion/react";
import { useRouter } from "next/navigation";
import { api, avatarTone, clearUnlocked, errorMessage, initials, money, walletNumber, type Activity, type MoneyRequest } from "@/lib/api";
import { BalanceCard } from "../components/BalanceCard";
import { useSendButton } from "../components/BottomNav";
import { ActivityList, RequestList } from "../components/Lists";
import { DepositSheet } from "../components/DepositSheet";
import { WithdrawSheet } from "../components/WithdrawSheet";
import { SendSheet } from "../components/SendSheet";
import { ReceiveSheet } from "../components/ReceiveSheet";
import { PayRequestSheet } from "../components/PayRequestSheet";
import { Sheet } from "../components/ui";
import { IconBank, IconBell, IconChevron, IconLogout, IconPlus, IconReceive, IconSend } from "../components/Icons";
import { useHiddenBalance, useWallet } from "./useWallet";
import { InstallButton } from "../components/InstallButton";
import { DownloadAppButton } from "../components/DownloadApp";
import { Stagger, StaggerItem, spring } from "../components/motion";

type Open =
  | null
  | { kind: "deposit" | "withdraw" | "receive" | "requests" }
  | { kind: "send"; to?: string }
  | { kind: "pay"; request: MoneyRequest };

export default function WalletHome() {
  const router = useRouter();
  const { me, activity, requests, error, setError, load } = useWallet();
  const [hidden, toggleHidden] = useHiddenBalance();
  const [open, setOpen] = useState<Open>(null);
  const [showAll, setShowAll] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);

  const people = useMemo(() => recentPeople(activity), [activity]);

  useSendButton(useCallback(() => setOpen({ kind: "send" }), []));

  // Home-screen shortcut "Send money" (from the PWA manifest) opens /wallet?action=send.
  useEffect(() => {
    if (new URLSearchParams(window.location.search).get("action") === "send") setOpen({ kind: "send" });
  }, []);

  if (!me) {
    return <main className="app"><div className="loading">{error ?? "Loading your wallet…"}</div></main>;
  }

  const incoming = requests.filter((r) => r.direction === "INCOMING" && r.status === "PENDING");
  const firstName = me.fullName.split(" ")[0];
  const close = () => setOpen(null);

  async function logout() {
    clearUnlocked();
    try {
      await api.logout();
    } finally {
      router.replace("/");
    }
  }

  async function act(r: MoneyRequest, fn: (id: string) => Promise<unknown>) {
    setBusyId(r.id);
    try {
      await fn(r.id);
      await load();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusyId(null);
    }
  }

  return (
    <Stagger as="main" className="app">
      <StaggerItem>
        <header className="topbar">
          <div className="hello">
            <motion.div className={`avatar ${avatarTone(me.fullName)}`} whileHover={{ rotate: -8 }} whileTap={{ scale: 0.9 }}>
              {initials(me.fullName)}
            </motion.div>
            <div style={{ minWidth: 0 }}>
              <small>Hi {firstName}</small>
              <b>Welcome back <motion.span style={{ display: "inline-block", originX: 0.7, originY: 0.7 }}
                                           animate={{ rotate: [0, 18, -8, 18, 0] }}
                                           transition={{ duration: 1.4, delay: 0.6, repeat: Infinity, repeatDelay: 6 }}>👋</motion.span></b>
            </div>
          </div>
          <div className="top-actions">
            <motion.button className="icon-btn" whileTap={{ scale: 0.88 }} onClick={() => setOpen({ kind: "requests" })}
                           aria-label={`Requests (${incoming.length} waiting)`}
                           animate={incoming.length > 0 ? { rotate: [0, -14, 12, -8, 6, 0] } : {}}
                           transition={{ duration: 0.8, repeat: incoming.length > 0 ? Infinity : 0, repeatDelay: 4 }}>
              <IconBell size={20} />
              <AnimatePresence>
                {incoming.length > 0 && (
                  <motion.span className="badge-dot" initial={{ scale: 0 }} animate={{ scale: 1 }} exit={{ scale: 0 }}
                               transition={spring}>{incoming.length}</motion.span>
                )}
              </AnimatePresence>
            </motion.button>
            <DownloadAppButton className="icon-btn" label="Download app" compact />
            <motion.button className="icon-btn" whileTap={{ scale: 0.88 }} onClick={logout} aria-label="Sign out" title="Sign out">
              <IconLogout size={19} />
            </motion.button>
          </div>
        </header>
      </StaggerItem>

      <InstallButton />
      {error && <div className="error" role="alert" style={{ marginBottom: 12 }}>{error}</div>}
      {me.frozen && (
        <div className="error" role="alert" style={{ marginBottom: 12 }}>
          Your account is frozen, so money can&apos;t move in or out. Please contact support.
        </div>
      )}
      {me.role === "ADMIN" && (
        <div className="notice" style={{ marginBottom: 12 }}>
          You&apos;re signed in as an admin. <a href="/admin" style={{ fontWeight: 800 }}>Open the admin dashboard →</a>
        </div>
      )}

      <StaggerItem>
        <div className="card-row">
          <motion.button className="pill-tag" onClick={() => setOpen({ kind: "deposit" })}
                         whileHover={{ scale: 1.05 }} whileTap={{ scale: 0.94 }}>
            <span className="dot"><IconPlus size={13} /></span>Add money
          </motion.button>
        </div>
        <BalanceCard name={me.fullName} balance={me.wallet.balance} currency={me.wallet.currency}
                     number={walletNumber(me.wallet.id)} hidden={hidden} onToggle={toggleHidden} />
      </StaggerItem>

      <StaggerItem>
        <nav className="actions" aria-label="Actions">
          {[
            { label: "Send", icon: <IconSend size={19} />, open: { kind: "send" } as Open, hl: false },
            { label: "Receive", icon: <IconReceive size={19} />, open: { kind: "receive" } as Open, hl: false },
            { label: "Top up", icon: <IconPlus size={19} />, open: { kind: "deposit" } as Open, hl: false },
            { label: "Withdraw", icon: <IconBank size={19} />, open: { kind: "withdraw" } as Open, hl: true },
          ].map((a, i) => (
            <motion.button key={a.label} className={`action ${a.hl ? "hl" : ""}`} onClick={() => setOpen(a.open)}
                           initial={{ opacity: 0, y: 16, scale: 0.9 }} animate={{ opacity: 1, y: 0, scale: 1 }}
                           transition={{ ...spring, delay: 0.25 + i * 0.06 }}
                           whileHover={{ y: -3 }} whileTap={{ scale: 0.92 }}>
              <motion.span className="ic" whileHover={{ rotate: a.label === "Send" ? 45 : a.label === "Receive" ? -45 : 0 }}>{a.icon}</motion.span>
              {a.label}
            </motion.button>
          ))}
        </nav>
      </StaggerItem>

      <AnimatePresence>
        {incoming.length > 0 && (
          <motion.div className="req-banner" key="req" layout
                      initial={{ opacity: 0, height: 0, scale: 0.95 }} animate={{ opacity: 1, height: "auto", scale: 1 }}
                      exit={{ opacity: 0, height: 0, scale: 0.95 }} transition={spring}>
            <div className={`avatar sm ${avatarTone(incoming[0].requesterName)}`}>{initials(incoming[0].requesterName)}</div>
            <div className="row-main">
              <div className="row-title">{incoming[0].requesterName} requested {money(incoming[0].amount, incoming[0].currency)}</div>
              <div className="row-sub">{incoming[0].note ?? "Payment request"}{incoming.length > 1 ? ` · +${incoming.length - 1} more` : ""}</div>
            </div>
            <motion.button className="btn small" whileTap={{ scale: 0.92 }} onClick={() => setOpen({ kind: "pay", request: incoming[0] })}>Pay</motion.button>
          </motion.div>
        )}
      </AnimatePresence>

      <StaggerItem>
        <section className="panel" aria-labelledby="qs">
          <div className="panel-head">
            <h2 id="qs">Quick Send</h2>
            <button className="link" onClick={() => setOpen({ kind: "send" })}>New <IconChevron size={14} /></button>
          </div>
          <div className="quick">
            <motion.button onClick={() => setOpen({ kind: "send" })} aria-label="Send to someone new" whileTap={{ scale: 0.9 }}>
              <motion.span className="add" whileHover={{ rotate: 90 }}><IconPlus size={20} /></motion.span><span className="name">New</span>
            </motion.button>
            {people.map((p, i) => (
              <motion.button key={p.handle} onClick={() => setOpen({ kind: "send", to: p.handle })} aria-label={`Send to ${p.name}`}
                             initial={{ opacity: 0, scale: 0.5 }} animate={{ opacity: 1, scale: 1 }}
                             transition={{ ...spring, delay: 0.35 + i * 0.05 }} whileHover={{ y: -4 }} whileTap={{ scale: 0.9 }}>
                <span className={`avatar lg ${avatarTone(p.name)}`}>{initials(p.name)}</span>
                <span className="name">{p.name.split(" ")[0]}</span>
              </motion.button>
            ))}
            {people.length === 0 && <span className="quick-empty" style={{ alignSelf: "center" }}>People you pay will appear here.</span>}
          </div>
        </section>
      </StaggerItem>

      <StaggerItem>
        <section className="panel" aria-labelledby="ra">
          <div className="panel-head">
            <h2 id="ra">Recent Activity</h2>
            {activity.length > 5 && (
              <button className="link" onClick={() => setShowAll((s) => !s)}>{showAll ? "Show less" : "See all"} <IconChevron size={14} /></button>
            )}
          </div>
          <ActivityList items={showAll ? activity : activity.slice(0, 5)} hidden={hidden} />
        </section>
      </StaggerItem>

      <AnimatePresence>
        {open?.kind === "deposit" && <DepositSheet key="deposit" me={me} onClose={close} onDone={load} />}
        {open?.kind === "withdraw" && <WithdrawSheet key="withdraw" me={me} onClose={close} onDone={load} />}
        {open?.kind === "send" && <SendSheet key="send" me={me} onClose={close} onDone={load} initialRecipient={open.to} />}
        {open?.kind === "receive" && <ReceiveSheet key="receive" me={me} onClose={close} onDone={load} />}
        {open?.kind === "pay" && <PayRequestSheet key={`pay-${open.request.id}`} me={me} request={open.request} onClose={close} onDone={load} />}
        {open?.kind === "requests" && (
          <Sheet key="requests" title="Requests" onClose={close}>
            <RequestList items={requests} busyId={busyId}
                         onPay={(r) => setOpen({ kind: "pay", request: r })}
                         onDecline={(r) => act(r, api.declineRequest)}
                         onCancel={(r) => act(r, api.cancelRequest)} />
          </Sheet>
        )}
      </AnimatePresence>
    </Stagger>
  );
}

/** The people you've exchanged money with, most recent first, one entry each. */
function recentPeople(activity: Activity[]): { name: string; handle: string }[] {
  const seen = new Set<string>();
  const out: { name: string; handle: string }[] = [];
  for (const a of activity) {
    if (a.counterpartyHandle && a.counterparty && !seen.has(a.counterpartyHandle)) {
      seen.add(a.counterpartyHandle);
      out.push({ name: a.counterparty, handle: a.counterpartyHandle });
    }
    if (out.length >= 8) break;
  }
  return out;
}
