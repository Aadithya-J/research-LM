import type { LucideIcon } from "lucide-react";
import {
  ArrowRight,
  ArrowUpRight,
  BrainCircuit,
  Check,
  FileText,
  Github,
  Layers3,
  MessageCircle,
  Network,
  Search,
  Sparkles,
  WandSparkles,
} from "lucide-react";
import Link from "next/link";
import Script from "next/script";
import { AuthAwareButton } from "@/components/auth-aware-button";
import { Button } from "@/components/ui/button";

type Capability = {
  number: string;
  title: string;
  description: string;
  icon: LucideIcon;
  accent: string;
};

const githubUrl = "https://github.com/Aadithya-J/research-LM";

const capabilities: Capability[] = [
  {
    number: "01",
    title: "Bring your sources together",
    description: "URLs, documents, pasted notes, and a research question become one searchable context.",
    icon: Layers3,
    accent: "text-primary",
  },
  {
    number: "02",
    title: "Ask without losing the thread",
    description: "Chat with your material and get concise answers grounded in the work you actually loaded.",
    icon: MessageCircle,
    accent: "text-accent",
  },
  {
    number: "03",
    title: "Turn reading into artifacts",
    description: "Move from raw sources to briefs, FAQs, mindmaps, and listenable audio in one workspace.",
    icon: WandSparkles,
    accent: "text-sky-300",
  },
];

const workflow = [
  { label: "Collect", icon: Search, detail: "URLs, files, notes" },
  { label: "Understand", icon: BrainCircuit, detail: "Summaries and answers" },
  { label: "Reuse", icon: Network, detail: "Maps, FAQs, audio" },
];

const structuredData = {
  "@context": "https://schema.org",
  "@type": "SoftwareApplication",
  name: "ResearchLM",
  applicationCategory: "Research Tool",
  operatingSystem: "Web",
  offers: { "@type": "Offer", price: "0", priceCurrency: "USD" },
  description: "A focused AI research workspace for turning sources into clear thinking.",
};

export default function Home() {
  return (
    <div className="relative overflow-hidden">
      <Script
        id="researchlm-ld-json"
        type="application/ld+json"
        strategy="afterInteractive"
        dangerouslySetInnerHTML={{ __html: JSON.stringify(structuredData) }}
      />

      <div className="pointer-events-none absolute inset-x-0 top-0 h-[42rem] overflow-hidden">
        <div className="research-grid absolute inset-0 opacity-70" />
        <div className="absolute left-[12%] top-12 h-64 w-64 rounded-full bg-primary/10 blur-3xl" />
        <div className="absolute right-[8%] top-36 h-72 w-72 rounded-full bg-accent/10 blur-3xl" />
      </div>

      <main className="relative mx-auto max-w-7xl px-5 sm:px-8">
        <section className="grid min-h-[calc(100vh-4.5rem)] items-center gap-14 py-20 lg:grid-cols-[1.04fr_.96fr] lg:gap-20 lg:py-28">
          <div>
            <div className="eyebrow mb-7 flex items-center gap-2">
              <span className="h-1.5 w-1.5 rounded-full bg-primary shadow-[0_0_12px_hsl(var(--primary))]" />
              ResearchLM / your thinking space
            </div>
            <h1 className="text-balance max-w-4xl text-5xl font-semibold leading-[0.98] tracking-[-0.065em] text-foreground sm:text-7xl lg:text-[5.7rem]">
              Turn scattered sources into{" "}
              <span className="bg-gradient-to-r from-primary via-emerald-200 to-accent bg-clip-text text-transparent">
                clear thinking.
              </span>
            </h1>
            <p className="mt-8 max-w-xl text-lg leading-8 text-muted-foreground sm:text-xl">
              ResearchLM is a calm, connected workspace for deep research. Bring in the material, ask better questions, and leave with something you can use.
            </p>
            <div className="mt-10 flex flex-col gap-3 sm:flex-row sm:items-center">
              <AuthAwareButton />
              <Button asChild variant="ghost" size="lg" className="justify-start rounded-full text-muted-foreground hover:text-foreground sm:justify-center">
                <Link href="#capabilities">
                  See how it works <ArrowRight className="ml-2 h-4 w-4" />
                </Link>
              </Button>
            </div>
            <div className="mt-12 flex flex-wrap items-center gap-x-6 gap-y-3 text-xs font-medium uppercase tracking-[0.15em] text-muted-foreground/65">
              <span className="inline-flex items-center gap-2"><Check className="h-3.5 w-3.5 text-primary" /> Source-grounded</span>
              <span className="inline-flex items-center gap-2"><Check className="h-3.5 w-3.5 text-primary" /> Built for focus</span>
              <span className="inline-flex items-center gap-2"><Check className="h-3.5 w-3.5 text-primary" /> Open source</span>
            </div>
          </div>

          <div className="relative mx-auto w-full max-w-[37rem] lg:mx-0 lg:justify-self-end">
            <div className="absolute -inset-8 rounded-[3rem] bg-primary/10 blur-3xl" />
            <div className="glass-panel relative rounded-[2rem] p-3 sm:p-4">
              <div className="rounded-[1.35rem] border border-white/[0.08] bg-[#0b1121] p-4 sm:p-5">
                <div className="flex items-center justify-between border-b border-white/[0.08] pb-4">
                  <div className="flex items-center gap-3">
                    <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary/15 text-primary"><Sparkles className="h-4 w-4" /></span>
                    <div>
                      <p className="text-xs font-semibold text-foreground">Research workspace</p>
                      <p className="text-[0.65rem] text-muted-foreground">3 sources connected</p>
                    </div>
                  </div>
                  <span className="flex items-center gap-1.5 text-[0.65rem] font-medium text-primary"><span className="h-1.5 w-1.5 rounded-full bg-primary" /> Live context</span>
                </div>
                <div className="grid gap-3 py-4 sm:grid-cols-[.85fr_1.15fr]">
                  <div className="space-y-3">
                    <div className="rounded-2xl border border-white/[0.08] bg-white/[0.035] p-3">
                      <div className="mb-3 flex items-center gap-2 text-xs font-medium text-muted-foreground"><FileText className="h-3.5 w-3.5 text-primary" /> Source stack</div>
                      {["The attention economy", "Designing for focus", "Research notes"].map((item, index) => (
                        <div key={item} className="mb-2 flex items-center gap-2 rounded-lg bg-white/[0.04] px-2.5 py-2 last:mb-0">
                          <span className={["h-1.5", "w-1.5", "rounded-full", index === 1 ? "bg-accent" : "bg-primary"].join(" ")} />
                          <span className="truncate text-[0.68rem] text-slate-300">{item}</span>
                        </div>
                      ))}
                    </div>
                    <div className="rounded-2xl border border-white/[0.08] bg-gradient-to-br from-primary/[0.12] to-transparent p-3">
                      <div className="mb-2 flex items-center justify-between text-xs text-muted-foreground"><span>Signal</span><span className="text-primary">+24%</span></div>
                      <div className="flex h-12 items-end gap-1.5">
                        {[28, 42, 34, 58, 47, 72, 64, 88, 76, 96].map((height, index) => <span key={index} className="flex-1 rounded-t bg-primary/70" style={{ height: String(height) + "%", opacity: 0.35 + index / 20 }} />)}
                      </div>
                    </div>
                  </div>
                  <div className="rounded-2xl border border-white/[0.08] bg-white/[0.035] p-4">
                    <div className="mb-5 flex items-center justify-between">
                      <div><p className="text-[0.65rem] uppercase tracking-[0.15em] text-primary">Research brief</p><p className="mt-1 text-sm font-semibold text-foreground">The shape of deep work</p></div>
                      <span className="rounded-full bg-accent/15 px-2 py-1 text-[0.6rem] text-accent">AI synthesized</span>
                    </div>
                    <div className="space-y-3">
                      <div className="h-2 w-11/12 rounded-full bg-white/15" /><div className="h-2 w-full rounded-full bg-white/10" /><div className="h-2 w-9/12 rounded-full bg-white/10" />
                      <div className="my-5 h-px bg-white/[0.08]" />
                      <div className="flex gap-3"><span className="mt-1 h-5 w-5 shrink-0 rounded-md bg-primary/20" /><div className="space-y-2"><div className="h-2 w-28 rounded-full bg-primary/40" /><div className="h-2 w-40 rounded-full bg-white/10" /></div></div>
                      <div className="flex gap-3"><span className="mt-1 h-5 w-5 shrink-0 rounded-md bg-accent/20" /><div className="space-y-2"><div className="h-2 w-36 rounded-full bg-accent/40" /><div className="h-2 w-24 rounded-full bg-white/10" /></div></div>
                    </div>
                    <div className="mt-7 flex items-center justify-between rounded-xl border border-primary/20 bg-primary/10 px-3 py-2.5"><span className="text-[0.68rem] text-primary">Ask anything about your sources</span><span className="flex h-6 w-6 items-center justify-center rounded-lg bg-primary text-primary-foreground"><ArrowUpRight className="h-3.5 w-3.5" /></span></div>
                  </div>
                </div>
                <div className="flex items-center justify-between border-t border-white/[0.08] pt-4 text-[0.65rem] text-muted-foreground"><span>Private by default</span><span className="inline-flex items-center gap-1.5"><span className="h-1.5 w-1.5 rounded-full bg-primary" /> Ready to explore</span></div>
              </div>
            </div>
            <div className="absolute -bottom-6 -left-6 hidden rounded-2xl border border-white/[0.1] bg-card/90 px-4 py-3 shadow-xl backdrop-blur md:block"><p className="text-[0.6rem] uppercase tracking-[0.15em] text-muted-foreground">One workspace</p><p className="mt-1 text-sm font-semibold text-foreground">Many ways to understand</p></div>
          </div>
        </section>

        <section id="capabilities" className="border-t border-white/[0.08] py-24 sm:py-32">
          <div className="grid gap-12 lg:grid-cols-[.75fr_1.25fr] lg:gap-24">
            <div>
              <p className="eyebrow">The research cockpit</p>
              <h2 className="mt-5 text-balance text-3xl font-semibold tracking-[-0.04em] sm:text-5xl">Less tab-switching. More connected thought.</h2>
              <p className="mt-6 max-w-md leading-7 text-muted-foreground">ResearchLM keeps your sources, context, and outputs close enough to think with. It feels simple because the complexity is doing its job underneath.</p>
            </div>
            <div className="grid gap-4 sm:grid-cols-3">
              {capabilities.map((capability) => {
                const Icon = capability.icon;
                return <article key={capability.number} className="group rounded-3xl border border-white/[0.08] bg-card/60 p-5 transition duration-300 hover:-translate-y-1 hover:border-primary/35 hover:bg-card"><div className="flex items-center justify-between"><span className="text-xs font-semibold tracking-[0.16em] text-muted-foreground/60">{capability.number}</span><Icon className={["h-5", "w-5", capability.accent].join(" ")} /></div><h3 className="mt-12 text-lg font-semibold tracking-tight">{capability.title}</h3><p className="mt-3 text-sm leading-6 text-muted-foreground">{capability.description}</p><div className="mt-8 h-1 w-8 rounded-full bg-white/10 transition-all duration-300 group-hover:w-16 group-hover:bg-primary" /></article>;
              })}
            </div>
          </div>
        </section>

        <section id="workflow" className="pb-24 sm:pb-32">
          <div className="glass-panel overflow-hidden rounded-[2rem] p-6 sm:p-10 lg:p-14">
            <div className="grid gap-12 lg:grid-cols-[.85fr_1.15fr] lg:items-center">
              <div><p className="eyebrow">A simple loop</p><h2 className="mt-5 text-balance text-3xl font-semibold tracking-[-0.04em] sm:text-5xl">From curiosity to something concrete.</h2><p className="mt-6 max-w-md leading-7 text-muted-foreground">Start with a question. ResearchLM helps you build a source-backed understanding, then package it for your next move.</p><Button asChild variant="outline" className="mt-8 rounded-full"><Link href="/auth">Start a notebook <ArrowUpRight className="ml-2 h-4 w-4" /></Link></Button></div>
              <div className="space-y-3">
                {workflow.map((item, index) => { const Icon = item.icon; return <div key={item.label} className="flex items-center gap-4 rounded-2xl border border-white/[0.08] bg-white/[0.035] p-4 sm:p-5"><span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary"><Icon className="h-5 w-5" /></span><div className="min-w-0 flex-1"><div className="flex items-center gap-3"><span className="text-base font-semibold">{item.label}</span>{index < workflow.length - 1 && <ArrowRight className="hidden h-4 w-4 text-muted-foreground/50 sm:block" />}</div><p className="mt-1 text-sm text-muted-foreground">{item.detail}</p></div><span className="text-xs font-semibold text-muted-foreground/45">0{index + 1}</span></div>; })}
              </div>
            </div>
          </div>
        </section>

        <section className="border-t border-white/[0.08] py-24 sm:py-32">
          <div className="mx-auto max-w-3xl text-center"><div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary/10 text-primary"><Sparkles className="h-5 w-5" /></div><h2 className="mt-7 text-balance text-4xl font-semibold tracking-[-0.05em] sm:text-6xl">Your next good idea is probably already in your notes.</h2><p className="mx-auto mt-6 max-w-xl text-lg leading-8 text-muted-foreground">Give it somewhere to connect. ResearchLM is free to start and open source to explore.</p><div className="mt-9 flex flex-col justify-center gap-3 sm:flex-row"><AuthAwareButton /><Button asChild variant="outline" size="lg" className="rounded-full"><Link href={githubUrl} target="_blank" rel="noopener noreferrer"><Github className="mr-2 h-4 w-4" /> View on GitHub</Link></Button></div></div>
        </section>
      </main>
    </div>
  );
}
