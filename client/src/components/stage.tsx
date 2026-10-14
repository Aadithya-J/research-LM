import type { Stage } from "@prisma/client";

const LABEL: Record<Stage, string> = { QUEUED: "Waiting", RUNNING: "Reading", READY: "Ready", FAILED: "Stopped" };

export function StageLabel({ stage }: { stage: Stage }) {
  if (stage === "READY") return <span className="text-pencil">{LABEL.READY}</span>;
  if (stage === "FAILED") return <span className="font-semibold text-redpen">{LABEL.FAILED}</span>;
  return <span className="marked font-semibold">{LABEL[stage]}</span>;
}

/** A highlighter stroke travelling along a line of text. */
export function Working({ label }: { label: string }) {
  return (
    <div role="status">
      <p className="font-semibold">{label}</p>
      <div className="mt-3 h-2 max-w-xs overflow-hidden rounded-full bg-desk">
        <div className="h-full w-1/3 animate-[stripe_1.8s_ease-in-out_infinite] bg-marker" />
      </div>
    </div>
  );
}
