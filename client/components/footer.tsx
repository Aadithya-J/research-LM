import Link from "next/link";
import { ArrowUpRight, Github, Heart, Sparkles } from "lucide-react";
import { DonationButton } from "@/components/ui/donation-button";

const githubUrl = "https://github.com/Aadithya-J/research-LM";

export function Footer() {
  return (
    <footer className="border-t border-white/[0.08] bg-card/60">
      <div className="mx-auto flex max-w-7xl flex-col gap-8 px-5 py-10 sm:px-8 md:flex-row md:items-end md:justify-between">
        <div className="space-y-4">
          <Link href="/" className="flex items-center gap-2 text-lg font-semibold tracking-tight">
            <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary text-primary-foreground">
              <Sparkles className="h-4 w-4" />
            </span>
            Research<span className="text-primary">LM</span>
          </Link>
          <div className="space-y-1 text-sm text-muted-foreground">
            <p>Make sense of more. Remember what matters.</p>
            <p className="text-xs text-muted-foreground/70">
              AI can be imperfect. Always double-check important conclusions.
            </p>
          </div>
        </div>

        <div className="flex flex-col items-start gap-4 md:items-end">
          <DonationButton variant="outline" size="sm" showIcon>
            Support ResearchLM
          </DonationButton>
          <div className="flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-muted-foreground">
            <Link href={githubUrl} target="_blank" rel="noopener noreferrer" className="inline-flex items-center gap-2 transition hover:text-primary">
              <Github className="h-4 w-4" /> Open source on GitHub <ArrowUpRight className="h-3 w-3" />
            </Link>
            <span className="inline-flex items-center gap-1.5">
              Made with <Heart className="h-3.5 w-3.5 fill-current text-rose-400" /> by Rithvik
            </span>
          </div>
          <p className="text-xs text-muted-foreground/50">© {new Date().getFullYear()} ResearchLM</p>
        </div>
      </div>
    </footer>
  );
}
