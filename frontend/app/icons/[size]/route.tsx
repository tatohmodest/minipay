import { ImageResponse } from "next/og";

/**
 * App icons drawn in code (no image files to keep in sync): /icons/192, /icons/512, /icons/maskable.
 * "maskable" leaves a safe margin because Android crops icons into circles/squircles.
 */
export async function GET(_req: Request, { params }: { params: Promise<{ size: string }> }) {
  const { size } = await params;
  const maskable = size === "maskable";
  const px = size === "192" ? 192 : 512;
  const mark = maskable ? px * 0.5 : px * 0.62;
  return new ImageResponse(
    (
      <div style={{ width: px, height: px, display: "flex", alignItems: "center", justifyContent: "center",
        background: "#0b1a14", borderRadius: maskable ? 0 : px * 0.22 }}>
        <div style={{ width: mark, height: mark, borderRadius: mark * 0.28, background: "#c6f16b",
          display: "flex", alignItems: "center", justifyContent: "center" }}>
          <svg width={mark * 0.56} height={mark * 0.56} viewBox="0 0 24 24" fill="#121411">
            <path d="M12 0c.6 6.6 5.4 11.4 12 12-6.6.6-11.4 5.4-12 12-.6-6.6-5.4-11.4-12-12C6.6 11.4 11.4 6.6 12 0z" />
          </svg>
        </div>
      </div>
    ),
    { width: px, height: px },
  );
}
