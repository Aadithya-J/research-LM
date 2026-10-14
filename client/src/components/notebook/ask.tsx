"use client";

import { type FormEvent, useEffect, useRef, useState } from "react";
import { askNotebook } from "~/server/actions";
import type { Turn } from "~/server/engine";
import { Working } from "../stage";
import { Prose } from "./prose";

export function Ask({ notebookId, ready, starters }: { notebookId: string; ready: boolean; starters: string[] }) {
  const [turns, setTurns] = useState<Turn[]>([]);
  const [draft, setDraft] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string>();
  const log = useRef<HTMLDivElement>(null);

  useEffect(() => {
    log.current?.scrollTo({ top: log.current.scrollHeight });
  }, [turns, pending]);

  async function ask(question: string) {
    const content = question.trim();
    if (!content || pending) return;
    const next: Turn[] = [...turns, { role: "user", content }];
    setTurns(next);
    setDraft("");
    setError(undefined);
    setPending(true);

    // Recent turns are enough context and keep requests small.
    const result = await askNotebook(notebookId, next.slice(-21)).catch(() => ({
      error: "The connection dropped. Try asking again.",
    }));
    if ("answer" in result) {
      setTurns([...next, { role: "assistant", content: result.answer }]);
    } else {
      setTurns(turns);
      setDraft(content);
      setError(result.error);
    }
    setPending(false);
  }

  return (
    <section aria-labelledby="ask-title" className="flex h-full min-h-[26rem] flex-col rounded-md bg-sheet">
      <h2 id="ask-title" className="border-b border-rule px-5 py-3.5 font-bold">
        Ask this notebook
      </h2>

      <div ref={log} aria-live="polite" className="flex-1 space-y-6 overflow-y-auto p-5">
        {!ready && <p className="text-pencil">You can ask questions once the brief is ready.</p>}
        {ready && turns.length === 0 && (
          <>
            <p className="text-pencil">
              Answers come from this notebook’s sources. The conversation clears when you leave the page.
            </p>
            {starters.length > 0 && (
              <ul className="space-y-1">
                {starters.map((starter) => (
                  <li key={starter}>
                    <button className="py-1.5 text-left font-semibold text-pen hover:underline" onClick={() => ask(starter)}>
                      {starter}
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
        {turns.map((turn, index) =>
          turn.role === "user" ? (
            <p key={index} className="whitespace-pre-wrap font-semibold text-pen [overflow-wrap:anywhere]">
              {turn.content}
            </p>
          ) : (
            <Prose key={index} small>
              {turn.content}
            </Prose>
          ),
        )}
        {pending && <Working label="Checking your sources" />}
      </div>

      <form
        className="border-t border-rule p-3"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          void ask(draft);
        }}
      >
        {error && (
          <p role="alert" className="px-1 pb-2 text-redpen">
            {error}
          </p>
        )}
        <div className="flex items-end gap-2">
          <textarea
            aria-label="Your question"
            placeholder="Type a question"
            rows={1}
            value={draft}
            disabled={!ready}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter" && !event.shiftKey && !event.nativeEvent.isComposing) {
                event.preventDefault();
                void ask(draft);
              }
            }}
            className="field field-sizing-content max-h-40 min-h-11 resize-none"
          />
          <button className="btn btn-pen" disabled={!ready || pending || !draft.trim()}>
            Ask
          </button>
        </div>
      </form>
    </section>
  );
}
