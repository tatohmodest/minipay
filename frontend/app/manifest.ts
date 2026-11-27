import type { MetadataRoute } from "next";

/**
 * Web App Manifest: what makes MiniPay installable ("Add to Home Screen"). Next serves it at
 * /manifest.webmanifest and links it from every page automatically.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "MiniPay",
    short_name: "MiniPay",
    description: "Send, receive, top up and cash out from one simple wallet.",
    id: "/wallet",
    start_url: "/wallet",
    scope: "/",
    display: "standalone",           // opens full screen, no browser bar, like a native app
    orientation: "portrait",
    background_color: "#f1f3ec",
    theme_color: "#0b1a14",
    categories: ["finance"],
    icons: [
      { src: "/icons/192", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/512", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/maskable", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
    shortcuts: [
      { name: "Send money", url: "/wallet?action=send", icons: [{ src: "/icons/192", sizes: "192x192" }] },
      { name: "Statistics", url: "/wallet/stats", icons: [{ src: "/icons/192", sizes: "192x192" }] },
    ],
  };
}
