import { Fragment } from "react";
import Link from "next/link";
import { PhoneMock } from "./components/landing/PhoneMock";
import { FeatureTabs } from "./components/landing/FeatureTabs";
import { FadeIn, FloatCard, HeroPhone, HeroTitle, Marquee } from "./components/landing/HeroMotion";
import { Reveal } from "./components/motion";
import { DownloadAppButton } from "./components/DownloadApp";
import {
  IconArrowRight, IconBag, IconBank, IconChat, IconHeart, IconHouse, IconLedger, IconLock, IconPlus, IconReceive, IconSend,
  IconShield, IconSparkle, IconUsers,
} from "./components/Icons";

export default function Landing() {
  return (
    <div className="lp">
      <header className="lp-hero">
        <div className="lp-wrap">
          <nav className="lp-nav" aria-label="Main">
            <Link href="/" className="brand on-dark"><span className="brand-mark"><IconSparkle size={16} /></span>MiniPay</Link>
            <div className="lp-links">
              <a href="#features">Features</a>
              <a href="#moments">Everyday use</a>
              <a href="#security">Security</a>
            </div>
            <div className="lp-cta">
              <DownloadAppButton className="btn glass lp-download" />
              <Link href="/login" className="btn ghost">Sign in</Link>
              <Link href="/signup" className="btn lime">Open an account</Link>
            </div>
          </nav>

          <div className="lp-hero-copy">
            <HeroTitle lead="The wallet that gets" accent="money moving." />
            <FadeIn delay={0.55}>
              <p>Send to anyone by phone number, request what you&apos;re owed, top up from mobile money and cash out
                in seconds. All from one simple wallet.</p>
            </FadeIn>
            <FadeIn delay={0.7} className="hero-actions">
              <Link href="/signup" className="btn lime hero-cta">Open a free account <IconArrowRight size={18} /></Link>
              <DownloadAppButton className="btn glass" />
            </FadeIn>
            <FadeIn delay={0.85}>
              <small>Free to open · Takes about a minute · 2% on top-ups and cash-outs, free transfers</small>
            </FadeIn>
          </div>

          <div className="lp-stage">
            <FloatCard className="f1" delay={0.9} rotate={-6}><span className="ic"><IconReceive size={18} /></span><div><b>+FCFA 25,000</b><small>From Bob · just now</small></div></FloatCard>
            <FloatCard className="f2" delay={1.1} rotate={4}><span className="ic"><IconPlus size={18} /></span><div><b>Money added</b><small>MTN Mobile Money</small></div></FloatCard>
            <FloatCard className="f3" delay={1.0} rotate={6}><span className="ic"><IconSend size={18} /></span><div><b>Sent to Grace</b><small>Rent · FCFA 90,000</small></div></FloatCard>
            <FloatCard className="f4" delay={1.2} rotate={-4}><span className="ic"><IconBank size={18} /></span><div><b>Cashed out</b><small>Orange Money · instant</small></div></FloatCard>
            <HeroPhone><PhoneMock variant="home" /></HeroPhone>
          </div>
        </div>
      </header>

      <div className="lp-strip">
        <Marquee items={["Instant transfers", "Money requests", "PIN on every payment", "Live statistics",
          "No monthly fees", "Installs like an app", "Locks when you leave", "Double-entry ledger"].map((t) => (
          <Fragment key={t}><IconSparkle size={14} /> {t}</Fragment>
        ))} />
      </div>

      <section className="lp-section" id="features">
        <div className="lp-wrap">
          <Reveal className="lp-head">
            <h2>Everything your money needs, in one place</h2>
            <p>Simple, fast and safe tools for how money really moves day to day.</p>
          </Reveal>
          <Reveal delay={0.1}><FeatureTabs /></Reveal>
        </div>
      </section>

      <section className="lp-section" id="moments" style={{ paddingTop: 20 }}>
        <div className="lp-wrap">
          <Reveal className="lp-head">
            <h2>Made for everyday moments</h2>
            <p>From splitting a bill to sending money home, MiniPay fits the way you already pay.</p>
          </Reveal>
          <div className="moments">
            <Moment cls="m1" icon={<IconUsers size={44} />} mini="Split 4 ways" title="Split the bill"
                    text="Request each friend's share and watch the payments land." />
            <Moment cls="m2" icon={<IconHouse size={44} />} mini="Paid · FCFA 90,000" title="Pay rent"
                    text="Send rent on time with a note, and keep the receipt." />
            <Moment cls="m3" icon={<IconHeart size={44} />} mini="+FCFA 50,000" title="Send money home"
                    text="Support family wherever they are, with just their number." />
            <Moment cls="m4" icon={<IconBag size={44} />} mini="New request" title="Get paid for work"
                    text="Small business? Request payment and get paid in seconds." />
          </div>
        </div>
      </section>

      <section className="lp-section lp-dark" id="security">
        <div className="lp-wrap">
          <Reveal className="lp-head">
            <h2>Safety built into every payment</h2>
            <p>The protections are part of how MiniPay is built, not an extra setting.</p>
          </Reveal>
          <div className="safe">
            <Reveal className="safe-card" delay={0}><span className="ic"><IconLock /></span><b>Your PIN on every payment</b>
              <p>Sending and withdrawing need your 4-digit PIN, and the app locks when you leave it. Five wrong tries lock the PIN for 15 minutes.</p></Reveal>
            <Reveal className="safe-card" delay={0.1}><span className="ic"><IconShield /></span><b>Passwords never stored</b>
              <p>Passwords, PINs and email codes are kept only as one-way hashes. Your session can&apos;t be read by page scripts.</p></Reveal>
            <Reveal className="safe-card" delay={0.2}><span className="ic"><IconLedger /></span><b>Every franc accounted for</b>
              <p>Each payment is written twice, as a debit and a credit, so the books always balance.</p></Reveal>
          </div>
        </div>
      </section>

      <section className="lp-final">
        <div className="lp-wrap">
          <Reveal className="lp-final-box">
            <h2>Open your wallet in about a minute.</h2>
            <Link href="/signup" className="btn hero-cta">Get started <IconArrowRight size={18} /></Link>
          </Reveal>
        </div>
      </section>

      <footer className="lp-foot">
        <div className="lp-wrap">
          <span>© {new Date().getFullYear()} MiniPay · A <b>LoopingBinary</b> project</span>
          <a className="chat-link" href="https://wa.me/237650318856" target="_blank" rel="noopener noreferrer">
            <IconChat size={16} /> Chat with me: <b>650 318 856</b>
          </a>
          <span><Link href="/login">Sign in</Link> · <Link href="/signup">Create account</Link></span>
        </div>
      </footer>

      <a className="chat-fab" href="https://wa.me/237650318856" target="_blank" rel="noopener noreferrer"
         aria-label="Chat with LoopingBinary on WhatsApp: 650 318 856">
        <IconChat size={22} />
        <span>Chat with me<small>650 318 856</small></span>
      </a>
    </div>
  );
}

function Moment({ cls, icon, mini, title, text }: {
  cls: string; icon: React.ReactNode; mini: string; title: string; text: string;
}) {
  const delay = { m1: 0, m2: 0.08, m3: 0.16, m4: 0.24 }[cls] ?? 0;
  return (
    <Reveal className={`moment ${cls}`} delay={delay}>
      <div className="moment-art">
        <span className="big">{icon}</span>
        <span className="mini" style={{ right: 18, top: 22 }}>{mini}</span>
      </div>
      <div className="moment-copy"><b>{title}</b><span>{text}</span></div>
    </Reveal>
  );
}
