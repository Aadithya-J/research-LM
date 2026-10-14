import Link from "next/link";
import type { ReactNode } from "react";
import { SignOut } from "~/components/sign-out";
import { TopBar } from "~/components/top-bar";
import { requireUser } from "~/server/auth";

export default async function DeskLayout({ children }: { children: ReactNode }) {
  await requireUser();
  return (
    <>
      <TopBar>
        <Link href="/notebooks" className="btn btn-quiet">
          Notebooks
        </Link>
        <SignOut />
      </TopBar>
      <main className="mx-auto w-full max-w-[84rem] flex-1 px-4 pb-16 pt-4 sm:px-8">{children}</main>
    </>
  );
}
