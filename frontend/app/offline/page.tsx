export const metadata = { title: "Offline · MiniPay" };

/** Shown by the service worker when there is no connection and the page isn't cached. */
export default function Offline() {
  return (
    <main className="app" style={{ display: "grid", placeItems: "center", textAlign: "center" }}>
      <div>
        <div className="success-ic" style={{ margin: "0 auto 18px" }}>
          <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden>
            <path d="M2 8.8a15 15 0 0 1 20 0M5 12.6a10 10 0 0 1 14 0M8.5 16.4a5 5 0 0 1 7 0M12 20h.01" />
          </svg>
        </div>
        <h1 style={{ fontSize: 24, margin: "0 0 8px" }}>You&apos;re offline</h1>
        <p className="muted" style={{ margin: "0 0 20px" }}>
          MiniPay needs a connection to show your balance and move money. Check your data or Wi-Fi.
        </p>
        <a className="btn" href="/wallet">Try again</a>
      </div>
    </main>
  );
}
