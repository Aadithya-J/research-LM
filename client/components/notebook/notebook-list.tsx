import { NotebookCard } from "@/components/notebook/notebook-card";
import { CreateNotebookDialog } from "@/components/notebook/create-notebook-dialog";
import { ArrowUpRight, BookOpen, Sparkles } from "lucide-react";

type NotebookSource = {
  id: string;
  sourceType: string;
  sourceUrl?: string | null;
  content?: string | null;
};

type Notebook = {
  id: string;
  title: string | null;
  topic: string | null;
  createdAt: Date;
  updatedAt: Date;
  sources?: NotebookSource[];
  processingStatus?: {
    status: "IN_QUEUE" | "IN_PROGRESS" | "PROCESSED" | "ERROR";
    message: string | null;
  } | null;
};

type NotebookListProps = {
  notebooks: Notebook[];
  userName?: string | null;
};

export function NotebookList({ notebooks, userName }: NotebookListProps) {
  const firstName = userName?.split(" ")[0] || "researcher";
  const processed = notebooks.filter((notebook) => notebook.processingStatus?.status === "PROCESSED").length;
  const sourceCount = notebooks.reduce((count, notebook) => count + (notebook.sources?.length || 0), 0);

  return (
    <div className="space-y-10" suppressHydrationWarning>
      <section className="relative overflow-hidden rounded-[2rem] border border-white/[0.08] bg-card/70 p-6 sm:p-9">
        <div className="research-grid pointer-events-none absolute inset-0 opacity-40" />
        <div className="relative flex flex-col gap-8 lg:flex-row lg:items-end lg:justify-between">
          <div>
            <p className="eyebrow">ResearchLM / workspace</p>
            <h1 className="mt-4 text-3xl font-semibold tracking-[-0.045em] sm:text-5xl">Welcome back, {firstName}.</h1>
            <p className="mt-4 max-w-xl leading-7 text-muted-foreground">Pick up an old thread or open a fresh notebook. Your source-grounded work lives here.</p>
          </div>
          <div className="flex shrink-0 items-center gap-3 rounded-2xl border border-primary/20 bg-primary/10 px-4 py-3 text-sm text-primary">
            <Sparkles className="h-4 w-4" />
            <span>Ready for your next question</span>
          </div>
        </div>
      </section>

      <section className="grid gap-3 sm:grid-cols-3">
        <div className="rounded-2xl border border-white/[0.08] bg-card/50 p-4"><p className="text-xs uppercase tracking-[0.14em] text-muted-foreground">Notebooks</p><p className="mt-3 text-2xl font-semibold">{notebooks.length}</p><p className="mt-1 text-xs text-muted-foreground">Your active research threads</p></div>
        <div className="rounded-2xl border border-white/[0.08] bg-card/50 p-4"><p className="text-xs uppercase tracking-[0.14em] text-muted-foreground">Completed</p><p className="mt-3 text-2xl font-semibold text-primary">{processed}</p><p className="mt-1 text-xs text-muted-foreground">Ready to revisit</p></div>
        <div className="rounded-2xl border border-white/[0.08] bg-card/50 p-4"><p className="text-xs uppercase tracking-[0.14em] text-muted-foreground">Sources loaded</p><p className="mt-3 text-2xl font-semibold text-accent">{sourceCount}</p><p className="mt-1 text-xs text-muted-foreground">Across every notebook</p></div>
      </section>

      <section className="space-y-5">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
          <div><p className="eyebrow">Your library</p><h2 className="mt-2 text-2xl font-semibold tracking-tight">Research notebooks</h2></div>
        <CreateNotebookDialog />
        </div>

      {notebooks.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-[2rem] border border-dashed border-white/[0.15] bg-card/40 px-6 py-20 text-center">
          <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-primary/10 text-primary"><BookOpen className="h-6 w-6" /></span>
          <h3 className="mt-5 text-xl font-semibold">Your library is quiet.</h3>
          <p className="mt-2 max-w-sm text-sm leading-6 text-muted-foreground">Start a notebook with a question, a URL, or a stack of documents. ResearchLM will take it from there.</p>
          <div className="mt-6 flex items-center gap-2 text-sm font-medium text-primary">Create your first notebook <ArrowUpRight className="h-4 w-4" /></div>
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {notebooks.map((notebook) => (
            <NotebookCard key={notebook.id} notebook={notebook} />
          ))}
        </div>
      )}
      </section>
    </div>
  );
}
