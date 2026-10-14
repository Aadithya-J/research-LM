"use client";

import { useRouter } from "next/navigation";
import { type FormEvent, useState } from "react";
import { authClient } from "~/lib/auth-client";

export function SignInForm({ startWithNew }: { startWithNew: boolean }) {
  const router = useRouter();
  const [isNew, setIsNew] = useState(startWithNew);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "");
    const credentials = { email: text("email").trim(), password: text("password") };

    setBusy(true);
    setError(undefined);
    const result = isNew
      ? await authClient.signUp.email({ ...credentials, name: text("name").trim() })
      : await authClient.signIn.email(credentials);

    if (result.error) {
      setError(result.error.message ?? "That didn’t work. Check your connection and try again.");
      setBusy(false);
      return;
    }
    router.replace("/notebooks");
    router.refresh();
  }

  return (
    <>
      <h1 className="text-3xl font-bold tracking-tight">{isNew ? "Create your account" : "Sign in"}</h1>
      <form onSubmit={submit} className="mt-8 grid gap-5">
        {isNew && <Input label="Name" name="name" autoComplete="name" />}
        <Input label="Email" name="email" type="email" autoComplete="email" />
        <Input
          label="Password"
          name="password"
          type="password"
          autoComplete={isNew ? "new-password" : "current-password"}
          minLength={isNew ? 8 : undefined}
          hint={isNew ? "At least 8 characters" : undefined}
        />
        {error && (
          <p role="alert" className="text-redpen">
            {error}
          </p>
        )}
        <button className="btn btn-pen" disabled={busy}>
          {busy ? "One moment…" : isNew ? "Create account" : "Sign in"}
        </button>
      </form>
      <p className="mt-6 text-pencil">
        {isNew ? "Already have an account?" : "New here?"}{" "}
        <button
          type="button"
          className="font-semibold text-pen underline underline-offset-3"
          onClick={() => {
            setIsNew(!isNew);
            setError(undefined);
          }}
        >
          {isNew ? "Sign in" : "Create an account"}
        </button>
      </p>
    </>
  );
}

function Input({ label, hint, ...input }: { label: string; hint?: string } & React.ComponentProps<"input">) {
  return (
    <label className="grid gap-1.5">
      <span className="font-semibold">{label}</span>
      <input required className="field" {...input} />
      {hint && <span className="text-sm text-pencil">{hint}</span>}
    </label>
  );
}
