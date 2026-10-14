"use client";

import { useRef, useState, useTransition } from "react";
import { deleteNotebook, renameNotebook } from "~/server/actions";

export function Heading({ id, title }: { id: string; title: string }) {
  const [editing, setEditing] = useState(false);
  const [busy, start] = useTransition();
  const confirm = useRef<HTMLDialogElement>(null);

  if (editing) {
    return (
      <form
        className="flex flex-wrap gap-2"
        action={(form) =>
          start(async () => {
            await renameNotebook(id, String(form.get("title")));
            setEditing(false);
          })
        }
      >
        <input name="title" aria-label="Notebook name" defaultValue={title} maxLength={120} required autoFocus className="field max-w-2xl text-xl font-bold" />
        <button className="btn btn-pen" disabled={busy}>
          Save name
        </button>
        <button type="button" className="btn btn-quiet" onClick={() => setEditing(false)}>
          Cancel
        </button>
      </form>
    );
  }

  return (
    <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-2">
      <h1 className="max-w-4xl text-[clamp(1.75rem,3.5vw,2.75rem)] font-bold leading-[1.1] tracking-tight [overflow-wrap:anywhere]">
        {title}
      </h1>
      <div className="-ml-3 flex sm:ml-0">
        <button className="btn btn-quiet" onClick={() => setEditing(true)}>
          Rename
        </button>
        <button className="btn btn-quiet" onClick={() => confirm.current?.showModal()}>
          Delete
        </button>
      </div>

      <dialog
        ref={confirm}
        aria-labelledby="delete-title"
        className="m-auto w-[min(26rem,calc(100vw-2rem))] rounded-md bg-sheet p-6 text-ink backdrop:bg-black/50"
      >
        <h2 id="delete-title" className="text-xl font-bold">
          Delete this notebook?
        </h2>
        <p className="mt-2 text-pencil">The brief, map, audio link and source list will be gone for good.</p>
        <div className="mt-6 flex justify-end gap-2">
          <button className="btn btn-line" onClick={() => confirm.current?.close()}>
            Keep it
          </button>
          <button className="btn bg-redpen text-on-pen" disabled={busy} onClick={() => start(() => deleteNotebook(id))}>
            Delete notebook
          </button>
        </div>
      </dialog>
    </div>
  );
}
