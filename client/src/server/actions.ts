"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { z } from "zod";
import { fileProblem } from "~/lib/files";
import { isStalled, isWorking } from "~/lib/progress";
import { currentUser, requireUser } from "./auth";
import { db } from "./db";
import { engine } from "./engine";
import { isOwnUpload, storeFile } from "./storage";

type Failure = { error: string };

const UNREACHABLE = "The research backend didn’t respond. Check that it is running, then try again.";

const webUrl = z.url({ protocol: /^https?$/, error: "Enter a full web address, starting with https://" }).max(2000);

const draftSchema = z
  .object({
    question: z
      .string()
      .trim()
      .max(500, "Keep the question under 500 characters")
      .refine((text) => text === "" || text.length >= 3, "Write at least 3 characters"),
    sources: z
      .array(
        z.discriminatedUnion("kind", [
          z.object({ kind: z.literal("LINK"), url: webUrl }),
          z.object({ kind: z.literal("FILE"), url: webUrl, label: z.string().min(1).max(255) }),
          z.object({ kind: z.literal("NOTE"), text: z.string().trim().min(1).max(200_000, "That note is too long") }),
        ]),
      )
      .max(50, "A notebook can hold up to 50 sources"),
  })
  .refine((draft) => draft.question || draft.sources.length, "Ask a question or add at least one source");

export type Draft = z.input<typeof draftSchema>;

const shorten = (text: string, max: number) => (text.length > max ? `${text.slice(0, max - 1).trimEnd()}…` : text);

function describe(source: z.output<typeof draftSchema>["sources"][number]) {
  switch (source.kind) {
    case "LINK":
      return new URL(source.url).hostname.replace(/^www\./, "");
    case "FILE":
      return source.label;
    case "NOTE":
      return shorten(source.text.split("\n", 1)[0] ?? "Note", 60);
  }
}

export async function createNotebook(input: Draft): Promise<Failure> {
  const user = await requireUser();
  const parsed = draftSchema.safeParse(input);
  if (!parsed.success) return { error: parsed.error.issues[0]?.message ?? "Check the form and try again" };
  const { question, sources } = parsed.data;

  if (sources.some((source) => source.kind === "FILE" && !isOwnUpload(user.id, source.url))) {
    return { error: "One of the files is no longer available. Remove it and upload it again." };
  }

  const labels = sources.map(describe);
  const notebook = await db.notebook.create({
    data: {
      ownerId: user.id,
      question: question || null,
      title: shorten(question || labels.slice(0, 2).join(" and "), 90),
      sources: {
        create: sources.map((source, position) => ({
          position,
          kind: source.kind,
          label: labels[position]!,
          url: source.kind === "NOTE" ? null : source.url,
          text: source.kind === "NOTE" ? source.text : null,
        })),
      },
    },
    include: { sources: { orderBy: { position: "asc" } } },
  });

  // Keep the notebook when the backend is down, so nothing typed is lost.
  await startResearch(notebook);
  redirect(`/notebooks/${notebook.id}`);
}

async function startResearch(notebook: Parameters<typeof engine.research>[0]) {
  try {
    await engine.research(notebook);
    return true;
  } catch (cause) {
    console.error("Could not start research", cause);
    await db.notebook.update({ where: { id: notebook.id }, data: { stage: "FAILED", stageNote: UNREACHABLE } });
    return false;
  }
}

async function ownNotebook(id: string) {
  const user = await requireUser();
  return db.notebook.findFirst({
    where: { id, ownerId: user.id },
    include: { sources: { orderBy: { position: "asc" } } },
  });
}

export async function rerunNotebook(id: string): Promise<Failure | void> {
  const notebook = await ownNotebook(id);
  if (!notebook) return { error: "This notebook no longer exists." };
  if (isWorking(notebook.stage) && !isStalled(notebook)) return;

  await db.notebook.update({ where: { id }, data: { stage: "QUEUED", stageNote: null } });
  await startResearch(notebook);
  revalidatePath(`/notebooks/${id}`);
}

export async function makeExtra(id: string, extra: "map" | "audio"): Promise<Failure | void> {
  const notebook = await ownNotebook(id);
  if (!notebook) return { error: "This notebook no longer exists." };
  if (notebook.stage !== "READY") return { error: "Wait until the brief is ready." };

  const field = extra === "map" ? "mapState" : "audioState";
  if (notebook[field] === "RUNNING") return;

  await db.notebook.update({ where: { id }, data: { [field]: "RUNNING" } });
  try {
    await engine[extra](id);
  } catch (cause) {
    console.error(`Could not start ${extra}`, cause);
    await db.notebook.update({ where: { id }, data: { [field]: "FAILED" } });
  }
  revalidatePath(`/notebooks/${id}`);
}

export async function renameNotebook(id: string, title: string): Promise<Failure | void> {
  const user = await requireUser();
  const name = title.trim().slice(0, 120);
  if (!name) return { error: "Give the notebook a name." };
  await db.notebook.updateMany({ where: { id, ownerId: user.id }, data: { title: name } });
  revalidatePath(`/notebooks/${id}`);
}

export async function deleteNotebook(id: string) {
  const user = await requireUser();
  await db.notebook.deleteMany({ where: { id, ownerId: user.id } });
  redirect("/notebooks");
}

const turnsSchema = z
  .array(z.object({ role: z.enum(["user", "assistant"]), content: z.string().trim().min(1).max(50_000) }))
  .min(1)
  .refine((turns) => turns.at(-1)?.role === "user");

export async function askNotebook(id: string, input: unknown): Promise<Failure | { answer: string }> {
  const notebook = await ownNotebook(id);
  if (!notebook) return { error: "This notebook no longer exists." };
  const turns = turnsSchema.safeParse(input);
  if (!turns.success) return { error: "Write a question first." };
  try {
    return { answer: await engine.ask(id, turns.data) };
  } catch (cause) {
    console.error("Could not answer question", cause);
    return { error: UNREACHABLE };
  }
}

export async function uploadFile(form: FormData): Promise<Failure | { url: string; label: string }> {
  const user = await currentUser();
  if (!user) return { error: "Your session ended. Sign in again." };
  const file = form.get("file");
  if (!(file instanceof File)) return { error: "Choose a file first." };
  const problem = fileProblem(file);
  if (problem) return { error: problem };
  try {
    return { url: await storeFile(user.id, file), label: file.name };
  } catch (cause) {
    console.error("Upload failed", cause);
    return { error: `${file.name} didn’t upload. Try again.` };
  }
}
