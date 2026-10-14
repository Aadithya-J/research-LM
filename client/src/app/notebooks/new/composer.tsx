"use client";

import { type DragEvent, type FormEvent, useRef, useState, useTransition } from "react";
import { FILE_TYPES, fileProblem } from "~/lib/files";
import { createNotebook, type Draft, uploadFile } from "~/server/actions";

type Item = { key: string; source: Draft["sources"][number] };

const KIND_NAME = { LINK: "Link", FILE: "File", NOTE: "Note" };
const newKey = () => Math.random().toString(36).slice(2);

const isLink = (text: string) => /^https?:\/\/\S+$/i.test(text);

export function Composer({ canUpload }: { canUpload: boolean }) {
  const [question, setQuestion] = useState("");
  const [items, setItems] = useState<Item[]>([]);
  const [entry, setEntry] = useState("");
  const [uploading, setUploading] = useState<string[]>([]);
  const [errors, setErrors] = useState<string[]>([]);
  const [dragging, setDragging] = useState(false);
  const [creating, startCreating] = useTransition();
  const picker = useRef<HTMLInputElement>(null);

  const add = (sources: Item["source"][]) =>
    setItems((current) => [...current, ...sources.map((source) => ({ key: newKey(), source }))]);

  /** One box takes both: a list of links becomes links, anything else is a note. */
  function readEntry(): Item["source"][] {
    const text = entry.trim();
    if (!text) return [];
    const parts = text.split(/\s+/);
    return parts.every(isLink) ? parts.map((url) => ({ kind: "LINK", url })) : [{ kind: "NOTE", text }];
  }

  function addEntry() {
    add(readEntry());
    setEntry("");
    setErrors([]);
  }

  async function addFiles(files: File[]) {
    const problems = files.map(fileProblem).filter((problem) => problem !== null);
    setErrors(problems);
    const usable = files.filter((file) => !fileProblem(file));
    setUploading((names) => [...names, ...usable.map((file) => file.name)]);

    for (const file of usable) {
      const form = new FormData();
      form.set("file", file);
      const result = await uploadFile(form).catch(() => ({ error: `${file.name} didn’t upload. Try again.` }));
      if ("error" in result) setErrors((current) => [...current, result.error]);
      else add([{ kind: "FILE", ...result }]);
      setUploading((names) => names.toSpliced(names.indexOf(file.name), 1));
    }
  }

  function drop(event: DragEvent) {
    event.preventDefault();
    setDragging(false);
    if (canUpload) void addFiles([...event.dataTransfer.files]);
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    // Include text still sitting in the box, so it is never silently dropped.
    const sources = [...items.map((item) => item.source), ...readEntry()];
    startCreating(async () => {
      const result = await createNotebook({ question, sources });
      if (result?.error) setErrors([result.error]);
    });
  }

  return (
    <form onSubmit={submit} className="mx-auto max-w-3xl">
      <h1 className="text-4xl font-bold tracking-tight">New notebook</h1>

      <label className="mt-8 block">
        <span className="text-lg font-bold">What do you want to find out?</span>
        <span className="mt-0.5 block text-pencil">
          Optional if you add sources. With no sources, ResearchLM searches the web for some.
        </span>
        <textarea
          value={question}
          onChange={(event) => setQuestion(event.target.value)}
          rows={2}
          maxLength={500}
          className="field mt-3 resize-none px-4 py-3 text-xl leading-snug"
        />
      </label>

      <fieldset
        className="mt-10"
        onDragOver={(event) => {
          event.preventDefault();
          setDragging(canUpload);
        }}
        onDragLeave={(event) => {
          if (!event.currentTarget.contains(event.relatedTarget as Node)) setDragging(false);
        }}
        onDrop={drop}
      >
        <legend className="text-lg font-bold">Sources</legend>
        <div className={`mt-3 rounded-md border bg-sheet ${dragging ? "border-pen ring-1 ring-pen" : "border-rule"}`}>
          {(items.length > 0 || uploading.length > 0) && (
            <ul className="divide-y divide-rule border-b border-rule">
              {items.map(({ key, source }) => {
                const text = source.kind === "NOTE" ? source.text : source.kind === "FILE" ? source.label : source.url;
                return (
                  <li key={key} className="flex items-center gap-4 pl-4">
                    <span className="w-9 shrink-0 text-sm font-semibold text-pencil">{KIND_NAME[source.kind]}</span>
                    <span className="min-w-0 flex-1 truncate">{text}</span>
                    <button
                      type="button"
                      className="btn btn-quiet"
                      aria-label={`Remove ${text.slice(0, 60)}`}
                      onClick={() => setItems(items.filter((item) => item.key !== key))}
                    >
                      Remove
                    </button>
                  </li>
                );
              })}
              {uploading.map((name, index) => (
                <li key={`${name}-${index}`} className="flex min-h-11 items-center gap-4 px-4 text-pencil">
                  <span className="w-9 shrink-0 text-sm font-semibold">File</span>
                  <span className="min-w-0 flex-1 truncate">{name}</span>
                  <span className="marked text-sm font-semibold">Uploading</span>
                </li>
              ))}
            </ul>
          )}

          <textarea
            aria-label="Paste links or a note"
            placeholder="Paste links, or type a note"
            value={entry}
            onChange={(event) => setEntry(event.target.value)}
            rows={4}
            className="block w-full resize-y bg-transparent px-4 py-3 placeholder:text-pencil/80 focus:outline-none"
          />
          <div className="flex flex-wrap items-center gap-2 border-t border-rule p-2">
            <button type="button" className="btn btn-line" disabled={!entry.trim()} onClick={addEntry}>
              Add
            </button>
            {canUpload ? (
              <>
                <button type="button" className="btn btn-line" onClick={() => picker.current?.click()}>
                  Choose files
                </button>
                <span className="px-1 text-sm text-pencil">or drop them here. PDF, Word, PowerPoint or Excel, up to 10 MB each.</span>
                <input
                  ref={picker}
                  type="file"
                  multiple
                  hidden
                  accept={Object.keys(FILE_TYPES).map((extension) => `.${extension}`).join(",")}
                  onChange={(event) => {
                    void addFiles([...(event.target.files ?? [])]);
                    event.target.value = "";
                  }}
                />
              </>
            ) : (
              <span className="px-1 text-sm text-pencil">File uploads are off until storage is set up.</span>
            )}
          </div>
        </div>
      </fieldset>

      <div role="alert">
        {errors.map((error) => (
          <p key={error} className="mt-4 text-redpen">
            {error}
          </p>
        ))}
      </div>

      <button className="btn btn-pen mt-8 min-h-12 px-6" disabled={creating || uploading.length > 0}>
        {creating ? "Creating…" : "Create notebook"}
      </button>
    </form>
  );
}
