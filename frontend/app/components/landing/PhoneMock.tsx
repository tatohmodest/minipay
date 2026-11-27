import { BalanceCard } from "../BalanceCard";
import { IconBank, IconPlus, IconReceive, IconSend, IconCheck } from "../Icons";

export type MockVariant = "home" | "send" | "receive" | "topup" | "withdraw";

/** A static phone showing a MiniPay screen. Illustrative sample data, used only on the landing page. */
export function PhoneMock({ variant = "home" }: { variant?: MockVariant }) {
  return (
    <div className="phone" aria-hidden>
      <div className="phone-screen">
        <div className="phone-notch" />
        {variant === "home" && <Home />}
        {variant === "send" && <Confirm title="Send money" who="Bob Mbarga" sub="•••• 0002" amount="FCFA 12,500" cta="Send FCFA 12,500" />}
        {variant === "receive" && <Confirm title="Request money" who="Alice Ngono" sub="will be asked to pay" amount="FCFA 3,000" cta="Request FCFA 3,000" />}
        {variant === "topup" && <Confirm title="Add money" who="MTN Mobile Money" sub="•••• 0001" amount="FCFA 25,000" cta="Add money" logo="MTN" />}
        {variant === "withdraw" && <Confirm title="Withdraw" who="Orange Money" sub="•••• 0001" amount="FCFA 4,500" cta="Withdraw" logo="OM" />}
      </div>
    </div>
  );
}

function Home() {
  return (
    <>
      <div className="topbar" style={{ marginBottom: 10 }}>
        <div className="hello">
          <div className="avatar">AN</div>
          <div><small>Hi Alice</small><b>Welcome back 👋</b></div>
        </div>
      </div>
      <BalanceCard name="Alice Ngono" balance={254530} currency="XAF" number="7281" />
      <div className="actions">
        <div className="action"><span className="ic"><IconSend size={16} /></span>Send</div>
        <div className="action"><span className="ic"><IconReceive size={16} /></span>Receive</div>
        <div className="action"><span className="ic"><IconPlus size={16} /></span>Top up</div>
        <div className="action hl"><span className="ic"><IconBank size={16} /></span>Withdraw</div>
      </div>
      <div className="panel">
        <div className="list-row">
          <div className="row-ic in"><IconReceive size={15} /></div>
          <div className="row-main"><div className="row-title">From Bob</div><div className="row-sub">Lunch · Today</div></div>
          <div className="row-amt in">+12,500</div>
        </div>
        <div className="list-row">
          <div className="row-ic"><IconSend size={15} /></div>
          <div className="row-main"><div className="row-title">To Grace</div><div className="row-sub">Rent · Yesterday</div></div>
          <div className="row-amt">−90,000</div>
        </div>
      </div>
    </>
  );
}

function Confirm({ title, who, sub, amount, cta, logo }: {
  title: string; who: string; sub: string; amount: string; cta: string; logo?: string;
}) {
  return (
    <div style={{ display: "grid", gap: 12 }}>
      <div style={{ textAlign: "center", fontWeight: 800, fontSize: 15, marginTop: 4 }}>{title}</div>
      <div className="who">
        <div className="avatar sm" style={logo ? { background: logo === "MTN" ? "#ffcb05" : "#ff7900", fontSize: 10 } : undefined}>
          {logo ?? who.split(" ").map((p) => p[0]).join("")}
        </div>
        <div className="row-main"><div className="row-title">{who}</div><div className="row-sub">{sub}</div></div>
      </div>
      <div className="panel" style={{ textAlign: "center", marginBottom: 0 }}>
        <div className="row-sub">Amount</div>
        <div style={{ fontSize: 26, fontWeight: 800, letterSpacing: "-0.02em" }}>{amount}</div>
      </div>
      <div className="summary" style={{ padding: 12, fontSize: 12 }}>
        <div className="summary-row" style={{ fontSize: 12 }}><span>Fee</span><b>Free</b></div>
        <div className="summary-row" style={{ fontSize: 12 }}><span>Arrives</span><b>Instantly</b></div>
      </div>
      <div style={{ display: "flex", justifyContent: "center", gap: 8, margin: "6px 0" }}>
        {[0, 1, 2, 3].map((i) => (
          <span key={i} style={{ width: 12, height: 12, borderRadius: 99, background: i < 3 ? "#121411" : "#e4e8dc" }} />
        ))}
      </div>
      <div className="btn lime" style={{ padding: "12px 14px", fontSize: 13 }}><IconCheck size={16} /> {cta}</div>
    </div>
  );
}
