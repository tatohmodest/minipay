import { ImageResponse } from "next/og";

// iPhone home-screen icon (iOS ignores the manifest icons).
export const size = { width: 180, height: 180 };
export const contentType = "image/png";

export default function AppleIcon() {
  return new ImageResponse(
    (
      <div style={{ width: 180, height: 180, display: "flex", alignItems: "center", justifyContent: "center", background: "#0b1a14" }}>
        <div style={{ width: 112, height: 112, borderRadius: 32, background: "#c6f16b", display: "flex", alignItems: "center", justifyContent: "center" }}>
          <svg width="64" height="64" viewBox="0 0 24 24" fill="#121411">
            <path d="M12 0c.6 6.6 5.4 11.4 12 12-6.6.6-11.4 5.4-12 12-.6-6.6-5.4-11.4-12-12C6.6 11.4 11.4 6.6 12 0z" />
          </svg>
        </div>
      </div>
    ),
    size,
  );
}
