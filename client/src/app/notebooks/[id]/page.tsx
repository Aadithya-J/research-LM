import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { cache } from "react";
import { Ask } from "~/components/notebook/ask";
import { Extra } from "~/components/notebook/extra";
import { Heading } from "~/components/notebook/heading";
import { Prose } from "~/components/notebook/prose";
import { Rerun } from "~/components/notebook/rerun";
import { TopicMap } from "~/components/notebook/topic-map";
import { type View, Views } from "~/components/notebook/views";
import { RefreshWhile } from "~/components/refresh-while";
import { Working } from "~/components/stage";
import { parseMap } from "~/lib/map";
import { isStalled, isWorking } from "~/lib/progress";
import { requireUser } from "~/server/auth";
import { db } from "~/server/db";

type Props = { params: Promise<{ id: string }> };

const load = cache(async (id: string) => {
  const user = await requireUser();
  const notebook = await db.notebook.findFirst({
    where: { id, ownerId: user.id },
    include: { sources: { orderBy: { position: "asc" } }, answers: { orderBy: { position: "asc" } } },
  });
  return notebook ?? notFound();
});

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  return { title: (await load((await params).id)).title };
}

export default async function NotebookPage({ params }: Props) {
  const notebook = await load((await params).id);
  const { id, sources, answers } = notebook;
  const stalled = isStalled(notebook);
  const working = isWorking(notebook.stage) && !stalled;
  const ready = notebook.stage === "READY";
  const map = parseMap(notebook.map);

  const brief = working ? (
    <>
      <Working label={notebook.stage === "QUEUED" ? "Waiting to start" : "Reading your sources and writing the brief"} />
      <p className="mt-5 text-pencil">This usually takes a few minutes. You can close the page and come back.</p>
    </>
  ) : !ready ? (
    <>
      <h2 className="text-xl font-bold">The brief didn’t finish</h2>
      <p className="mb-6 mt-2 max-w-prose text-pencil [overflow-wrap:anywhere]">
        {stalled
          ? "The backend stopped reporting progress, most likely because it restarted."
          : (notebook.stageNote ?? "Something went wrong while reading the sources.")}
      </p>
      <Rerun id={id} />
    </>
  ) : (
    <Prose>{notebook.brief || "The brief came back empty. The sources may not contain readable text."}</Prose>
  );

  const views: View[] = [{ name: "Brief", body: brief }];

  if (ready) {
    views.push(
      {
        name: "Questions",
        body: answers.length ? (
          <dl className="space-y-9">
            {answers.map((item) => (
              <div key={item.id}>
                <dt className="mb-2 max-w-[42rem] text-lg font-bold leading-snug">{item.question}</dt>
                <dd>
                  <Prose>{item.answer}</Prose>
                </dd>
              </div>
            ))}
          </dl>
        ) : (
          <p className="text-pencil">No prepared questions for this notebook. Ask your own instead.</p>
        ),
      },
      {
        name: "Map",
        body: (
          <Extra
            notebookId={id}
            extra="map"
            state={notebook.mapState}
            pitch="Lay out the main topics and how they connect."
            action="Draw the map"
            working="Drawing the map"
          >
            {map && <TopicMap root={map} />}
          </Extra>
        ),
      },
      {
        name: "Listen",
        body: (
          <Extra
            notebookId={id}
            extra="audio"
            state={notebook.audioState}
            pitch="Turn the notebook into a short spoken overview. The voice is computer-generated."
            action="Record the overview"
            working="Writing and recording the overview"
          >
            {notebook.audioUrl && <audio controls preload="metadata" src={notebook.audioUrl} className="w-full max-w-xl" />}
          </Extra>
        ),
      },
    );
  }

  views.push({
    name: `Sources (${sources.length})`,
    body: sources.length ? (
      <ol className="divide-y divide-rule">
        {sources.map((source) => (
          <li key={source.id} className="py-4 first:pt-0 last:pb-0">
            {source.url ? (
              <a href={source.url} target="_blank" rel="noreferrer" className="group block">
                <span className="font-semibold text-pen group-hover:underline">{source.label}</span>
                {source.kind === "LINK" && <span className="mt-0.5 block text-sm text-pencil [overflow-wrap:anywhere]">{source.url}</span>}
              </a>
            ) : (
              <details>
                <summary className="font-semibold">{source.label}</summary>
                <p className="mt-3 whitespace-pre-wrap font-read leading-relaxed [overflow-wrap:anywhere]">{source.text}</p>
              </details>
            )}
          </li>
        ))}
      </ol>
    ) : (
      <p className="text-pencil">You didn’t add any sources, so this notebook uses pages found by searching the web.</p>
    ),
  });

  return (
    <>
      <RefreshWhile active={working || notebook.mapState === "RUNNING" || notebook.audioState === "RUNNING"} />
      <Heading id={id} title={notebook.title} />
      {notebook.question && notebook.question !== notebook.title && (
        <p className="mt-3 max-w-3xl text-lg text-pencil">{notebook.question}</p>
      )}
      <Views
        views={views}
        ask={<Ask notebookId={id} ready={ready} starters={answers.slice(0, 3).map((item) => item.question)} />}
      />
    </>
  );
}
