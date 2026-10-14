import type { Stage } from "@prisma/client";

const STALL_MS = 20 * 60 * 1000;

export const isWorking = (stage: Stage) => stage === "QUEUED" || stage === "RUNNING";

/** The backend does not resume jobs cut off by a restart, so treat long silence as a failure. */
export const isStalled = (notebook: { stage: Stage; updatedAt: Date }) =>
  isWorking(notebook.stage) && Date.now() - notebook.updatedAt.getTime() > STALL_MS;
