"use client";

import type { ExtraState } from "@prisma/client";
import { type ReactNode, useState, useTransition } from "react";
import { makeExtra } from "~/server/actions";
import { Working } from "../stage";

type Props = {
  notebookId: string;
  extra: "map" | "audio";
  state: ExtraState;
  /** Set when a finished result exists. It stays visible while a new one is made. */
  children?: ReactNode;
  pitch: string;
  action: string;
  working: string;
};

/** Shared request, progress and retry handling for the map and the audio. */
export function Extra({ notebookId, extra, state, children, pitch, action, working }: Props) {
  const [starting, start] = useTransition();
  const [error, setError] = useState<string>();
  const busy = starting || state === "RUNNING";

  const request = () =>
    start(async () => {
      const result = await makeExtra(notebookId, extra).catch(() => ({ error: "The connection dropped. Try again." }));
      setError(result?.error);
    });

  return (
    <div className="space-y-6">
      {children}
      {!children && !busy && <p className="max-w-prose text-pencil">{pitch}</p>}
      {(error || (state === "FAILED" && !busy)) && (
        <p role="alert" className="text-redpen">
          {error ?? "That didn’t finish. Nothing else in the notebook was affected."}
        </p>
      )}
      {busy ? (
        <Working label={working} />
      ) : (
        <button className={`btn ${children ? "btn-line" : "btn-pen"}`} onClick={request}>
          {children ? "Make a new version" : state === "FAILED" ? "Try again" : action}
        </button>
      )}
    </div>
  );
}
