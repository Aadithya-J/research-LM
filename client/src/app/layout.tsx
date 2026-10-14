import type { Metadata } from "next";
import { Schibsted_Grotesk, Source_Serif_4 } from "next/font/google";
import type { ReactNode } from "react";
import { SITE } from "~/lib/site";
import "./globals.css";

const grotesk = Schibsted_Grotesk({ subsets: ["latin"], variable: "--font-grotesk" });
const serif = Source_Serif_4({ subsets: ["latin"], variable: "--font-serif" });

export const metadata: Metadata = {
  metadataBase: new URL(process.env.BETTER_AUTH_URL || "http://localhost:3000"),
  title: { default: `${SITE.name}: ${SITE.tagline.toLowerCase()}`, template: `%s · ${SITE.name}` },
  description: SITE.summary,
  authors: [{ name: SITE.author, url: SITE.repository }],
};

export default function Layout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" className={`${grotesk.variable} ${serif.variable}`}>
      <body className="flex min-h-dvh flex-col">{children}</body>
    </html>
  );
}
