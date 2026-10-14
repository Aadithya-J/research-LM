"use client";

import Link from "next/link";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import {
  ArrowUpRight,
  Clock,
  CheckCircle2,
  AlertCircle,
  Loader2,
  FileText,
} from "lucide-react";
import { DeleteNotebookMenu } from "@/components/notebook/delete-notebook-menu";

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

type NotebookCardProps = {
  notebook: Notebook;
};

const statusConfig = {
  IN_QUEUE: {
    icon: Clock,
    label: "In Queue",
    variant: "secondary" as const,
  },
  IN_PROGRESS: {
    icon: Loader2,
    label: "Processing",
    variant: "default" as const,
  },
  PROCESSED: {
    icon: CheckCircle2,
    label: "Processed",
    variant: "secondary" as const,
  },
  ERROR: {
    icon: AlertCircle,
    label: "Error",
    variant: "destructive" as const,
  },
};

export function NotebookCard({ notebook }: NotebookCardProps) {
  const status = notebook.processingStatus?.status || "IN_QUEUE";
  const statusInfo = statusConfig[status];
  const StatusIcon = statusInfo.icon;

  return (
    <Link
      href={`/notebook/${notebook.id}`}
      data-umami-event="frontend_notebook_open_click"
      data-umami-event-notebook-id={notebook.id}
      data-umami-event-status={status}
    >
      <Card className="group relative h-full overflow-hidden border-white/[0.08] bg-card/60 p-0 transition duration-300 hover:-translate-y-1 hover:border-primary/35 hover:bg-card">
        <div className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-primary via-accent to-transparent opacity-60" />
        <CardHeader className="p-5 pb-3">
          <div className="flex flex-col sm:flex-row sm:justify-between sm:items-start gap-1">
            <CardTitle className="line-clamp-2 text-base font-semibold tracking-tight sm:text-lg">
              {notebook.title || "Untitled Notebook"}
            </CardTitle>
            <Badge
              variant={statusInfo.variant}
              className="flex items-center gap-1 w-fit text-xs px-2 py-1"
            >
              <StatusIcon className="h-3 w-3" />
              {statusInfo.label}
            </Badge>
          </div>
        </CardHeader>
        <CardContent className="px-5 pb-5 pt-0">
          {notebook.topic ? (
            <p className="text-xs sm:text-sm text-muted-foreground line-clamp-2 mb-1">
              {notebook.topic}
            </p>
          ) : (
            <p className="text-xs sm:text-sm text-muted-foreground italic mb-1">
              No topic provided
            </p>
          )}
          {notebook.processingStatus?.message && (
            <p className="text-xs text-muted-foreground mt-1 line-clamp-2">
              {notebook.processingStatus.message}
            </p>
          )}
          <div className="mt-6 flex items-center justify-between border-t border-white/[0.08] pt-4">
            <p className="text-xs text-muted-foreground/75">
              Created{" "}
              {new Date(notebook.createdAt).toLocaleDateString("en-US", {
                timeZone: "UTC",
                year: "numeric",
                month: "short",
                day: "numeric",
              })}
            </p>
            {notebook.sources && notebook.sources.length > 0 && (
              <div className="flex items-center text-xs text-muted-foreground gap-1">
                <FileText className="h-3 w-3 text-primary" />
                <span>
                  {notebook.sources.length} source
                  {notebook.sources.length !== 1 ? "s" : ""}
                </span>
              </div>
            )}
          </div>
        </CardContent>
        <ArrowUpRight className="absolute bottom-5 right-5 h-4 w-4 text-muted-foreground/30 transition group-hover:text-primary" />
        <DeleteNotebookMenu
          notebookId={notebook.id}
          className="absolute bottom-2 right-2 z-10"
        />
      </Card>
    </Link>
  );
}
