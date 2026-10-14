"use client";

import { type ReactNode, useState } from "react";

export type View = { name: string; body: ReactNode };

/** The document on the left and the question panel beside it. On small screens the panel becomes a view. */
export function Views({ views, ask }: { views: View[]; ask: ReactNode }) {
  const [current, setCurrent] = useState(views[0]?.name);
  const asking = current === "Ask";
  // Second in line, so it is on screen without scrolling the tabs on a phone.
  const names = views.map((view) => view.name).toSpliced(1, 0, "Ask");

  return (
    <div className="mt-6 grid items-start gap-5 lg:grid-cols-[minmax(0,1fr)_25rem]">
      <div className="min-w-0 lg:col-start-1 lg:row-start-1">
        <nav aria-label="Notebook views" className="flex gap-1 overflow-x-auto">
          {names.map((name) => (
            <button
              key={name}
              aria-current={name === current ? "page" : undefined}
              onClick={() => setCurrent(name)}
              className={`min-h-11 shrink-0 rounded-t-md px-4 font-semibold ${name === "Ask" ? "lg:hidden" : ""} ${
                name === current ? "bg-sheet text-ink" : "text-pencil hover:text-ink"
              }`}
            >
              {name}
            </button>
          ))}
        </nav>
        {views.map(({ name, body }) => (
          <div
            key={name}
            // The first view fills in for "Ask" when the panel is already visible beside it.
            className={`rounded-b-md rounded-tr-md bg-sheet p-5 sm:p-10 ${
              name === current ? "" : asking && name === views[0]?.name ? "hidden lg:block" : "hidden"
            }`}
          >
            {body}
          </div>
        ))}
      </div>
      <aside
        className={`${asking ? "max-lg:-mt-5" : "max-lg:hidden"} h-[calc(100dvh-13rem)] lg:sticky lg:top-4 lg:mt-11 lg:h-[calc(100dvh-17rem)]`}
      >
        {ask}
      </aside>
    </div>
  );
}
