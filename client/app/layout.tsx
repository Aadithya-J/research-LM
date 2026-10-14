import type { Metadata } from "next";
import { Oxanium } from "next/font/google";
import Script from "next/script";
import "./globals.css";
import { Toaster } from "@/components/ui/sonner";
import { Header } from "@/components/header";
import { Footer } from "@/components/footer";

const oxanium = Oxanium({
  subsets: ["latin"],
});

export const metadata: Metadata = {
  metadataBase: new URL(
    process.env.NEXT_PUBLIC_BASE_URL || "http://localhost:3000"
  ),
  title: {
    default:
      "ResearchLM — Your research, made clear",
    template: "%s | ResearchLM",
  },
  description:
    "ResearchLM turns scattered sources into clear briefs, grounded answers, visual maps, FAQs, and audio overviews.",
  keywords: [
    "AI research assistant",
    "research automation",
    "document analysis",
    "web scraping",
    "AI summaries",
    "interactive Q&A",
    "audio overviews",
    "visual mindmaps",
    "FAQ generation",
    "Bright Data",
    "CrewAI",
    "vector search",
    "knowledge management",
    "research tools",
    "academic research",
    "content synthesis",
    "multi-source research",
    "geo-unrestricted access",
    "NotebookLM alternative",
  ],
  authors: [{ name: "Rithvik", url: "https://github.com/Aadithya-J/research-LM" }],
  creator: "Rithvik",
  publisher: "ResearchLM",
  category: "Research Tools",
  classification: "AI Research Assistant",
  openGraph: {
    title:
      "ResearchLM — Your research, made clear",
    description:
      "A focused research workspace for turning sources into useful thinking. Upload documents, add URLs, ask grounded questions, and create briefs, maps, FAQs, and audio overviews.",
    type: "website",
    url: process.env.NEXT_PUBLIC_BASE_URL || "http://localhost:3000",
    siteName: "ResearchLM",
    locale: "en_US",
    images: [
      {
        url: "/og.png",
        width: 1200,
        height: 630,
        alt: "ResearchLM research workspace with source analysis, summaries, Q&A, audio overviews, and mindmaps",
        type: "image/png",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    creator: "@Aadithya-J",
    title:
      "ResearchLM — Your research, made clear",
    description:
      "A calm, powerful workspace for reading deeply, asking better questions, and keeping research connected.",
    images: ["/og.png"],
  },
  robots: {
    index: true,
    follow: true,
    googleBot: {
      index: true,
      follow: true,
      "max-video-preview": -1,
      "max-image-preview": "large",
      "max-snippet": -1,
    },
  },
  alternates: {
    canonical: process.env.NEXT_PUBLIC_BASE_URL || "http://localhost:3000",
  },
  other: {
    "application-name": "ResearchLM",
    "mobile-web-app-capable": "yes",
    "apple-mobile-web-app-capable": "yes",
    "apple-mobile-web-app-status-bar-style": "default",
    "apple-mobile-web-app-title": "ResearchLM",
    "format-detection": "telephone=no",
  },
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en">
      <body className={`${oxanium.className} antialiased`}>
        <Script
          defer
          src="https://mtwnanalytics.xyz/script.js"
          data-website-id="d09597b1-692e-4f54-a378-97e224b7630b"
          strategy="afterInteractive"
        />
        <Header />
        <main className="min-h-screen pt-4">{children}</main>
        <Footer />
        <Toaster />
      </body>
    </html>
  );
}
