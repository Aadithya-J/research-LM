import Link from "next/link";
import type { ReactNode } from "react";

export function Wordmark() {
  return (
    <Link href="/" className="text-lg font-bold tracking-tight">
      Research<span className="marked">LM</span>
    </Link>
  );
}

export function TopBar({ children }: { children?: ReactNode }) {
  return (
    <header className="mx-auto flex w-full max-w-[84rem] items-center justify-between gap-4 px-4 py-3 sm:px-8">
      <Wordmark />
      <div className="flex items-center gap-1 sm:gap-2">{children}</div>
    </header>
  );
}
