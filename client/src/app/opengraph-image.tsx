import { ImageResponse } from "next/og";
import { SITE } from "~/lib/site";

export const alt = `${SITE.name}: ${SITE.tagline}`;
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default function Image() {
  return new ImageResponse(
    (
      <div style={{ display: "flex", flexDirection: "column", justifyContent: "space-between", width: "100%", height: "100%", padding: 80, background: "#e9eef2", color: "#16202b" }}>
        <div style={{ fontSize: 40, fontWeight: 700 }}>{SITE.name}</div>
        <div style={{ display: "flex", flexDirection: "column", alignItems: "flex-start", fontSize: 104, lineHeight: 1.15 }}>
          <div>Ask your reading</div>
          <div style={{ background: "#ffe14a", padding: "0 16px", marginLeft: -16 }}>a question</div>
        </div>
      </div>
    ),
    size,
  );
}
