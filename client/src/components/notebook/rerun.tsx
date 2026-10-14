"use client";

import { useTransition } from "react";
import { rerunNotebook } from "~/server/actions";

export function Rerun({ id }: { id: string }) {
  const [busy, start] = useTransition();
  return (
    <button
      className="btn btn-pen"
      disabled={busy}
      onClick={() =>
        start(async () => {
          await rerunNotebook(id);
        })
      }
    >
      {busy ? "Starting…" : "Try again"}
    </button>
  );
}
