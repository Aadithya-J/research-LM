"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowUpRight, BookOpen, Github, LogOut, Menu, Sparkles, User } from "lucide-react";
import { Button } from "@/components/ui/button";
import { authClient } from "@/lib/auth-client";
import { toast } from "sonner";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@/components/ui/sheet";

const githubUrl = "https://github.com/Aadithya-J/research-LM";

function Brand() {
  return (
    <div className="flex items-center gap-3">
      <span className="relative flex h-9 w-9 items-center justify-center overflow-hidden rounded-xl bg-primary text-primary-foreground shadow-[0_0_28px_hsl(var(--primary)/.28)]">
        <span className="absolute inset-0 bg-[radial-gradient(circle_at_30%_20%,white/50,transparent_32%)]" />
        <Sparkles className="relative h-4 w-4" strokeWidth={2.5} />
      </span>
      <span className="text-[1.05rem] font-semibold tracking-tight text-foreground">
        Research<span className="text-primary">LM</span>
      </span>
      <span className="hidden rounded-full border border-primary/25 bg-primary/10 px-2 py-0.5 text-[0.6rem] font-semibold uppercase tracking-[0.16em] text-primary sm:inline-flex">
        beta
      </span>
    </div>
  );
}

export function HeaderClient() {
  const router = useRouter();
  const { data: session } = authClient.useSession();

  const handleSignOut = async () => {
    try {
      const { error } = await authClient.signOut();
      if (error) {
        toast.error("Could not sign out");
        return;
      }
      router.push("/auth");
      router.refresh();
    } catch {
      toast.error("Could not sign out");
    }
  };

  return (
    <header className="sticky top-0 z-50 w-full border-b border-white/[0.08] bg-background/80 backdrop-blur-xl">
      <div className="mx-auto flex h-[4.5rem] max-w-7xl items-center justify-between px-5 sm:px-8">
        <Link
          href="/"
          aria-label="ResearchLM home"
          className="transition-opacity hover:opacity-80"
          data-umami-event="frontend_logo_click"
          data-umami-event-section="header"
        >
          <Brand />
        </Link>

        <nav className="hidden items-center gap-1 lg:flex">
          <Link className="rounded-full px-4 py-2 text-sm text-muted-foreground transition hover:bg-white/[0.06] hover:text-foreground" href="/#capabilities">
            Capabilities
          </Link>
          <Link className="rounded-full px-4 py-2 text-sm text-muted-foreground transition hover:bg-white/[0.06] hover:text-foreground" href="/#workflow">
            Workflow
          </Link>
          <Link
            className="flex items-center gap-1 rounded-full px-4 py-2 text-sm text-muted-foreground transition hover:bg-white/[0.06] hover:text-foreground"
            href={githubUrl}
            target="_blank"
            rel="noopener noreferrer"
          >
            <Github className="h-3.5 w-3.5" />
            GitHub
            <ArrowUpRight className="h-3 w-3" />
          </Link>
        </nav>

        <div className="flex items-center gap-2">
          {session?.user ? (
            <>
              <Link href="/dashboard" className="hidden items-center gap-2 rounded-full border border-white/[0.1] px-4 py-2 text-sm font-medium transition hover:border-primary/50 hover:bg-primary/10 sm:flex">
                <BookOpen className="h-4 w-4 text-primary" />
                Workspace
              </Link>
              <div className="hidden items-center gap-2 pl-2 text-sm text-muted-foreground xl:flex">
                <span className="flex h-8 w-8 items-center justify-center rounded-full bg-accent/15 text-accent">
                  <User className="h-4 w-4" />
                </span>
                <span className="max-w-32 truncate">{session.user.name || session.user.email}</span>
              </div>
              <Button
                variant="ghost"
                size="icon"
                className="hidden sm:inline-flex"
                onClick={handleSignOut}
                aria-label="Sign out"
                data-umami-event="frontend_sign_out_click"
                data-umami-event-section="header"
              >
                <LogOut className="h-4 w-4" />
              </Button>
              <Sheet>
                <SheetTrigger asChild>
                  <Button variant="ghost" size="icon" className="sm:hidden" aria-label="Open menu">
                    <Menu className="h-5 w-5" />
                  </Button>
                </SheetTrigger>
                <SheetContent side="right" className="w-[18rem] border-white/[0.1] bg-card p-6">
                  <SheetHeader>
                    <SheetTitle className="text-left text-foreground">ResearchLM</SheetTitle>
                  </SheetHeader>
                  <div className="mt-8 flex flex-col gap-3">
                    <Link href="/dashboard" className="flex items-center gap-3 rounded-xl bg-primary/10 px-4 py-3 font-medium text-primary">
                      <BookOpen className="h-4 w-4" /> Workspace
                    </Link>
                    <Link href={githubUrl} target="_blank" rel="noopener noreferrer" className="flex items-center gap-3 rounded-xl px-4 py-3 text-muted-foreground hover:bg-white/[0.05] hover:text-foreground">
                      <Github className="h-4 w-4" /> GitHub
                    </Link>
                    <div className="my-3 border-t border-white/[0.1]" />
                    <Button variant="ghost" className="justify-start gap-3 px-4" onClick={handleSignOut}>
                      <LogOut className="h-4 w-4" /> Sign out
                    </Button>
                  </div>
                </SheetContent>
              </Sheet>
            </>
          ) : (
            <>
              <Link href="/auth" className="hidden px-3 py-2 text-sm text-muted-foreground transition hover:text-foreground sm:block">
                Sign in
              </Link>
              <Button asChild className="rounded-full px-5 shadow-[0_0_24px_hsl(var(--primary)/.18)]">
                <Link href="/auth" data-umami-event="frontend_get_started_click" data-umami-event-section="header">
                  Open workspace <ArrowUpRight className="ml-2 h-4 w-4" />
                </Link>
              </Button>
            </>
          )}
        </div>
      </div>
    </header>
  );
}
