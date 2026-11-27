import { ImageResponse } from "next/og";

// Browser tab icon (favicon), drawn in code.
export const size = { width: 64, height: 64 };
export const contentType = "image/png";

export default function Icon() {
  return new ImageResponse(
    (
      <div style={{ width: 64, height: 64, display: "flex", alignItems: "center", justifyContent: "center",
        background: "#c6f16b", borderRadius: 16 }}>
        <svg width="36" height="36" viewBox="0 0 24 24" fill="#121411">
          <path d="M12 0c.6 6.6 5.4 11.4 12 12-6.6.6-11.4 5.4-12 12-.6-6.6-5.4-11.4-12-12C6.6 11.4 11.4 6.6 12 0z" />
        </svg>
      </div>
    ),
    size,
  );
}
