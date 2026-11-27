import type { Metadata, Viewport } from "next";
import { Plus_Jakarta_Sans } from "next/font/google";
import { Providers } from "./components/Providers";
import "./globals.css";

// Self-hosted by Next at build time: no request to Google from the user's browser.
const font = Plus_Jakarta_Sans({ subsets: ["latin"], weight: ["400", "500", "600", "700", "800"], variable: "--font" });

export const metadata: Metadata = {
  metadataBase: new URL("https://minipay.loopingbinary.com"),
  title: "MiniPay",
  description: "Send, receive, top up and cash out from one simple wallet.",
  applicationName: "MiniPay",
  // iPhone: open full screen from the home screen, with a dark status bar.
  appleWebApp: { capable: true, title: "MiniPay", statusBarStyle: "black-translucent" },
  formatDetection: { telephone: false },
};

export const viewport: Viewport = {
  themeColor: "#0b1a14",
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",   // draw under the iPhone notch; safe-area padding is handled in CSS
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className={font.variable}>
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
