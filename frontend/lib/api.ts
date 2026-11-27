// Typed client for the MiniPay API. The session lives in an HttpOnly cookie that the browser sends
// automatically; this code never sees or stores the token.

export type Me = {
  id: string;
  fullName: string;
  email: string;
  phone: string;
  role: "USER" | "ADMIN";
  frozen: boolean;
  wallet: { id: string; currency: string; balance: number };
};

export type Channel = "MTN_MOMO" | "ORANGE_MONEY" | "CARD" | "BANK";

export type Receipt = {
  transactionId: string;
  type: "DEPOSIT" | "WITHDRAWAL" | "TRANSFER";
  amount: number;
  fee: number;
  currency: string;
  reference: string | null;
  createdAt: string;
  newBalance: number;
  replayed: boolean;
};

export type Recipient = { userId: string; fullName: string; maskedPhone: string; currency: string };

export type Activity = {
  transactionId: string;
  kind: "DEPOSIT" | "WITHDRAWAL" | "SENT" | "RECEIVED" | "FEE" | "REFUND";
  direction: "IN" | "OUT";
  amount: number;
  currency: string;
  counterparty: string | null;
  /** The other person's phone number on transfers; used for one-tap Quick Send. */
  counterpartyHandle: string | null;
  note: string | null;
  balanceAfter: number;
  createdAt: string;
};

export type MoneyRequest = {
  id: string;
  direction: "INCOMING" | "OUTGOING";
  requesterName: string;
  payerName: string;
  amount: number;
  currency: string;
  note: string | null;
  status: "PENDING" | "PAID" | "DECLINED" | "CANCELLED";
  transactionId: string | null;
  createdAt: string;
  updatedAt: string;
};

export type PeriodKey = "TODAY" | "WEEK" | "MONTH" | "YEAR";
export type PeriodTotals = { in: number; out: number; previousIn: number; previousOut: number };
export type Stats = {
  currency: string;
  balance: number;
  periods: Record<PeriodKey, PeriodTotals>;
  months: { month: string; in: number; out: number }[];
};

export type Limits = Record<string, { withdrawalMin: number | null; withdrawalMax: number | null }>;
export type Fees = {
  collectionPercent: number; payoutPercent: number; transferPercent: number; limits: Limits;
  /** true = deposits and withdrawals are real MTN / Orange money through PayUnit. */
  mobileMoney?: boolean;
};

/** A real mobile-money deposit or payout. PENDING while the phone prompt / transfer is in progress. */
export type MomoPayment = {
  id: string;
  kind: "COLLECTION" | "PAYOUT";
  status: "PENDING" | "SUCCESS" | "FAILED";
  amount: number;
  fee: number;
  currency: string;
  channel: "MTN_MOMO" | "ORANGE_MONEY";
  phone: string;
  name: string | null;
  message: string | null;
  createdAt: string;
  newBalance: number;
};
export type SignupResult = { status: "VERIFY_EMAIL"; maskedEmail: string };

export type AdminOverview = {
  users: number;
  verifiedUsers: number;
  frozenUsers: number;
  pendingRequests: number;
  customerFunds: { currency: string; amount: number }[];
  feesEarned: { currency: string; amount: number }[];
  settlement: { currency: string; amount: number }[];
  byType: { type: string; currency: string; count: number; volume: number }[];
  last14Days: { date: string; volume: number; fees: number; count: number }[];
  dailyCurrency: string;
  totalDebits: number;
  totalCredits: number;
  ledgerBalanced: boolean;
};
export type AdminUser = {
  id: string; fullName: string; email: string; phone: string; role: string; emailVerified: boolean;
  frozen: boolean; currency: string | null; balance: number; createdAt: string;
};
export type AdminTx = {
  id: string; type: string; status: string; amount: number; fee: number; currency: string;
  from: string; to: string; reference: string | null; createdAt: string;
};

/** RFC 7807 error body from the backend (maskedEmail is set when the email isn't verified yet). */
export type Problem = { title?: string; status: number; detail?: string; maskedEmail?: string };

export class ApiError extends Error {
  constructor(public status: number, public problem: Problem) {
    super(problem.detail ?? problem.title ?? `Request failed (${status})`);
  }
}

async function call<T>(method: "GET" | "POST", path: string, body?: unknown, idempotencyKey?: string): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (idempotencyKey) headers["Idempotency-Key"] = idempotencyKey;

  let res: Response;
  try {
    res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
      credentials: "same-origin",
    });
  } catch {
    throw new ApiError(0, { status: 0, title: "Offline", detail: "Can't reach MiniPay. Check your connection." });
  }
  const text = await res.text();
  let json: unknown = undefined;
  try {
    json = text ? JSON.parse(text) : undefined;
  } catch {
    // Non-JSON body (e.g. the proxy's HTML error page when the backend is down)
  }
  if (!res.ok) {
    const problem = (json as Problem) ?? { status: res.status };
    if (res.status >= 500 && !problem.detail) {
      problem.detail = "MiniPay is temporarily unavailable. Please try again.";
    }
    throw new ApiError(res.status, problem);
  }
  return json as T;
}

// Amounts go over the wire as strings ("2500.50") so no JavaScript floating-point rounding can happen;
// the backend parses them straight into BigDecimal.
export const api = {
  signup: (b: { fullName: string; email: string; phone: string; password: string; pin: string; currency: string }) =>
    call<SignupResult>("POST", "/api/auth/signup", b),
  verifyEmail: (identifier: string, code: string) => call<Me>("POST", "/api/auth/verify-email", { identifier, code }),
  resendCode: (identifier: string) => call<void>("POST", "/api/auth/resend-code", { identifier }),
  fees: () => call<Fees>("GET", "/api/fees"),
  login: (identifier: string, password: string) => call<Me>("POST", "/api/auth/login", { identifier, password }),
  logout: () => call<void>("POST", "/api/auth/logout"),
  me: () => call<Me>("GET", "/api/me"),
  unlock: (pin: string) => call<void>("POST", "/api/session/unlock", { pin }),
  forgotPin: () => call<{ maskedEmail: string }>("POST", "/api/session/forgot-pin"),
  resetPin: (code: string, newPin: string) => call<void>("POST", "/api/session/reset-pin", { code, newPin }),
  forgotPassword: (identifier: string) => call<void>("POST", "/api/auth/forgot-password", { identifier }),
  resetPassword: (identifier: string, code: string, newPassword: string) =>
    call<void>("POST", "/api/auth/reset-password", { identifier, code, newPassword }),

  activity: (limit = 30) => call<Activity[]>("GET", `/api/wallet/activity?limit=${limit}`),
  stats: () =>
    call<Stats>("GET", `/api/wallet/stats?tz=${encodeURIComponent(Intl.DateTimeFormat().resolvedOptions().timeZone)}`),
  lookup: (q: string) => call<Recipient>("GET", `/api/wallet/recipients?q=${encodeURIComponent(q)}`),
  deposit: (key: string, amount: string, channel: Channel, account: string) =>
    call<Receipt>("POST", "/api/wallet/deposits", { amount, channel, account }, key),
  withdraw: (key: string, amount: string, channel: Channel, account: string, pin: string) =>
    call<Receipt>("POST", "/api/wallet/withdrawals", { amount, channel, account, pin }, key),
  momoDeposit: (key: string, amount: string, channel: Channel, phone: string) =>
    call<MomoPayment>("POST", "/api/wallet/momo/deposits", { amount, channel, phone }, key),
  momoPayout: (key: string, amount: string, channel: Channel, phone: string, name: string, note: string, pin: string) =>
    call<MomoPayment>("POST", "/api/wallet/momo/payouts", { amount, channel, phone, name, note, pin }, key),
  momoStatus: (id: string) => call<MomoPayment>("GET", `/api/wallet/momo/${id}`),
  send: (key: string, recipient: string, amount: string, note: string, pin: string) =>
    call<Receipt>("POST", "/api/wallet/transfers", { recipient, amount, note, pin }, key),

  requests: () => call<MoneyRequest[]>("GET", "/api/requests"),

  adminOverview: (currency = "XAF") => call<AdminOverview>("GET", `/api/admin/overview?currency=${currency}`),
  adminUsers: (q = "") => call<AdminUser[]>("GET", `/api/admin/users?q=${encodeURIComponent(q)}`),
  adminTransactions: (type = "ALL") => call<AdminTx[]>("GET", `/api/admin/transactions?type=${type}`),
  adminFreeze: (id: string, frozen: boolean) =>
    call<AdminUser>("POST", `/api/admin/users/${id}/${frozen ? "freeze" : "unfreeze"}`),
  createRequest: (from: string, amount: string, note: string) =>
    call<MoneyRequest>("POST", "/api/requests", { from, amount, note }),
  payRequest: (id: string, pin: string) => call<MoneyRequest>("POST", `/api/requests/${id}/pay`, { pin }),
  declineRequest: (id: string) => call<MoneyRequest>("POST", `/api/requests/${id}/decline`),
  cancelRequest: (id: string) => call<MoneyRequest>("POST", `/api/requests/${id}/cancel`),
};

/**
 * App lock: the time of the last successful unlock/sign-in, kept in sessionStorage. sessionStorage is
 * wiped when the app/tab is closed, so reopening the app always asks for the PIN.
 */
export const LOCK_KEY = "mp_unlocked_at";
export function markUnlocked() {
  try { sessionStorage.setItem(LOCK_KEY, String(Date.now())); } catch { /* storage blocked */ }
}
export function wasUnlocked(): boolean {
  try { return sessionStorage.getItem(LOCK_KEY) !== null; } catch { return false; }
}
export function clearUnlocked() {
  try { sessionStorage.removeItem(LOCK_KEY); } catch { /* ignore */ }
}

/** A 401 means the session is gone: clear the cookie (so the proxy stops redirecting to /wallet) and go to login. */
export async function endSession(go: (path: string) => void) {
  clearUnlocked();
  try { await api.logout(); } catch { /* already gone */ }
  go("/login");
}

/** Any PIN field can open the "forgot PIN" flow, which lives in AppLock (mounted in the wallet layout). */
export const FORGOT_PIN_EVENT = "minipay:forgot-pin";
export function openForgotPin() {
  window.dispatchEvent(new Event(FORGOT_PIN_EVENT));
}

/** One key per user action, reused if that same action is retried. */
export function newKey(): string {
  return crypto.randomUUID();
}

export function money(amount: number, currency: string): string {
  // MiniPay uses whole amounts only, in every currency: "FCFA 10,000", never "10,000.50".
  return new Intl.NumberFormat("en-US", { style: "currency", currency, minimumFractionDigits: 0, maximumFractionDigits: 0 })
    .format(amount);
}

export function errorMessage(e: unknown): string {
  return e instanceof Error ? e.message : "Something went wrong";
}

/**
 * Fee preview, rounded the same way as the server (half-up to the currency's decimals).
 * The server is the source of truth; this is only so the user sees the cost before confirming.
 */
export function feeFor(amount: number, percent: number, currency: string): number {
  void currency;
  // Whole units, half-up, exactly like the server: 2% of 1,234 = 24.68 -> 25.
  return Math.round((amount * percent) / 100 + 1e-9);
}

/** Checks an amount string before sending: positive, and no more decimals than the currency allows. */
export function amountError(value: string, currency: string, max?: number): string | null {
  if (!value) return "Enter an amount";
  void currency;
  if (!/^\d+$/.test(value)) return "Use whole numbers only, without decimals";
  const n = Number(value);
  if (n <= 0) return "Amount must be more than zero";
  if (max !== undefined && n > max) return "That's more than your balance";
  return null;
}

export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join("");
}

/** A stable avatar colour per person (same name -> same colour everywhere). */
export function avatarTone(name: string): string {
  let h = 0;
  for (const ch of name) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  return `c${h % 6}`;
}

/** "Wallet ending 1A2B" style number from the wallet id: never a real card number. */
export function walletNumber(id: string): string {
  return id.replace(/-/g, "").slice(-4).toUpperCase();
}

export function shortDate(iso: string): string {
  return new Date(iso).toLocaleDateString([], { weekday: "long", day: "numeric", month: "long" });
}

export function relativeTime(iso: string): string {
  const d = new Date(iso);
  const diff = (Date.now() - d.getTime()) / 1000;
  if (diff < 60) return "Just now";
  if (diff < 3600) return `${Math.floor(diff / 60)} min ago`;
  const today = new Date();
  if (d.toDateString() === today.toDateString()) {
    return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }
  return d.toLocaleDateString([], { day: "numeric", month: "short" }) +
    " · " + d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

/** Cameroon mobile number -> its network (from the prefix), or null if unknown. */
export function networkOf(phone: string): "MTN_MOMO" | "ORANGE_MONEY" | null {
  let d = phone.replace(/\D/g, "");
  if (d.startsWith("00")) d = d.slice(2);
  while (d.startsWith("237") && d.length > 9) d = d.slice(3);
  if (d.startsWith("0") && d.length === 10) d = d.slice(1);
  if (!/^6\d{8}$/.test(d)) return null;
  const p2 = d.slice(0, 2), p3 = Number(d.slice(0, 3));
  if (p2 === "67" || p2 === "68" || (p3 >= 650 && p3 <= 654)) return "MTN_MOMO";
  if (p2 === "69" || (p3 >= 655 && p3 <= 659)) return "ORANGE_MONEY";
  return null;
}
