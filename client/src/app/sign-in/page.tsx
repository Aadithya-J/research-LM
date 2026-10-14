import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { TopBar } from "~/components/top-bar";
import { currentUser } from "~/server/auth";
import { SignInForm } from "./form";

export const metadata: Metadata = { title: "Sign in" };

export default async function SignIn({ searchParams }: { searchParams: Promise<Record<string, unknown>> }) {
  if (await currentUser()) redirect("/notebooks");
  return (
    <>
      <TopBar />
      <main className="mx-auto w-full max-w-[25rem] flex-1 px-4 py-10 sm:py-20">
        <SignInForm startWithNew={"new" in (await searchParams)} />
      </main>
    </>
  );
}
