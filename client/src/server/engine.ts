import "server-only";
import type { Notebook, Source } from "@prisma/client";

/** Client for the Java research backend's internal API. */
async function post<T>(path: string, body?: object): Promise<T> {
  const { BACKEND_API_URL, BACKEND_API_KEY } = process.env;
  if (!BACKEND_API_URL || !BACKEND_API_KEY) {
    throw new Error("Set BACKEND_API_URL and BACKEND_API_KEY to reach the research backend");
  }

  const response = await fetch(new URL(path, BACKEND_API_URL), {
    method: "POST",
    headers: { "content-type": "application/json", "x-internal-api-key": BACKEND_API_KEY },
    body: body && JSON.stringify(body),
    signal: AbortSignal.timeout(120_000),
  });
  if (!response.ok) {
    throw new Error(`${path} returned ${response.status}: ${(await response.text()).slice(0, 300)}`);
  }
  return response.json() as Promise<T>;
}

const BACKEND_KIND = { LINK: "URL", FILE: "UPLOAD", NOTE: "MANUAL" } as const;

export type Turn = { role: "user" | "assistant"; content: string };

export const engine = {
  research: (notebook: Pick<Notebook, "id" | "question"> & { sources: Source[] }) =>
    post("/api/research", {
      notebook_id: notebook.id,
      topic: notebook.question,
      sources: notebook.sources.map(({ kind, url, text }) => ({
        source_type: BACKEND_KIND[kind],
        source_url: url,
        source_content: text,
      })),
    }),

  map: (id: string) => post(`/api/research/mindmap/${id}`),

  audio: (id: string) => post(`/api/research/audio-overview/${id}`),

  ask: async (id: string, turns: Turn[]) =>
    (await post<{ response: string }>("/api/chat/message", { notebook_id: id, messages: turns })).response,
};
