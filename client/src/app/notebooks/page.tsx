import type { Metadata } from "next";
import Link from "next/link";
import { RefreshWhile } from "~/components/refresh-while";
import { StageLabel } from "~/components/stage";
import { when } from "~/lib/dates";
import { isStalled, isWorking } from "~/lib/progress";
import { requireUser } from "~/server/auth";
import { db } from "~/server/db";

export const metadata: Metadata = { title: "Notebooks" };

export default async function Notebooks({ searchParams }: { searchParams: Promise<{ q?: string | string[] }> }) {
  const user = await requireUser();
  const { q } = await searchParams;
  const query = (Array.isArray(q) ? q[0] : q)?.trim() ?? "";

  const notebooks = await db.notebook.findMany({
    where: { ownerId: user.id, ...(query && { title: { contains: query, mode: "insensitive" } }) },
    orderBy: { updatedAt: "desc" },
    select: { id: true, title: true, stage: true, updatedAt: true, _count: { select: { sources: true } } },
  });

  if (!notebooks.length && !query) return <EmptyDesk />;

  return (
    <>
      <RefreshWhile active={notebooks.some((notebook) => isWorking(notebook.stage) && !isStalled(notebook))} />
      <div className="flex flex-wrap items-end justify-between gap-4">
        <h1 className="text-4xl font-bold tracking-tight">Notebooks</h1>
        <div className="flex w-full gap-2 sm:w-auto">
          <form role="search" className="flex-1">
            <input type="search" name="q" defaultValue={query} aria-label="Find a notebook" placeholder="Find a notebook" className="field" />
          </form>
          <Link href="/notebooks/new" className="btn btn-pen shrink-0">
            New notebook
          </Link>
        </div>
      </div>

      {notebooks.length ? (
        <ul className="mt-8 divide-y divide-rule rounded-md bg-sheet">
          {notebooks.map((notebook) => (
            <li key={notebook.id}>
              <Link
                href={`/notebooks/${notebook.id}`}
                className="group grid gap-x-6 gap-y-1 px-5 py-4 sm:grid-cols-[1fr_6rem_6rem_9rem] sm:items-baseline"
              >
                <span className="text-lg font-semibold leading-snug group-hover:text-pen">{notebook.title}</span>
                <span className="flex flex-wrap gap-x-4 text-[0.9375rem] text-pencil sm:contents">
                  <span>
                    {notebook._count.sources} {notebook._count.sources === 1 ? "source" : "sources"}
                  </span>
                  <span>
                    <StageLabel stage={isStalled(notebook) ? "FAILED" : notebook.stage} />
                  </span>
                  <span className="sm:text-right">{when(notebook.updatedAt)}</span>
                </span>
              </Link>
            </li>
          ))}
        </ul>
      ) : (
        <p className="mt-10 text-lg text-pencil">
          No notebook title contains “{query}”.{" "}
          <Link href="/notebooks" className="text-pen underline underline-offset-3">
            Show all notebooks
          </Link>
        </p>
      )}
    </>
  );
}

function EmptyDesk() {
  return (
    <div className="max-w-xl py-12 sm:py-20">
      <h1 className="text-4xl font-bold tracking-tight">Start with something you need to read</h1>
      <p className="mt-4 text-lg leading-relaxed text-pencil">
        Paste a link, drop in a PDF, or just write a question. Your notebooks will be listed here.
      </p>
      <Link href="/notebooks/new" className="btn btn-pen mt-8">
        New notebook
      </Link>
    </div>
  );
}
