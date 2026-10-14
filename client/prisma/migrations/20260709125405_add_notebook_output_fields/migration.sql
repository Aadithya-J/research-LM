-- AlterTable
ALTER TABLE "notebook_outputs" ADD COLUMN     "audioOverviewUrl" TEXT,
ADD COLUMN     "mindmap" TEXT;

-- CreateTable
CREATE TABLE "notebook_faqs" (
    "id" TEXT NOT NULL,
    "question" TEXT NOT NULL,
    "answer" TEXT NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,
    "notebookOutputId" TEXT NOT NULL,

    CONSTRAINT "notebook_faqs_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE INDEX "notebook_faqs_notebookOutputId_idx" ON "notebook_faqs"("notebookOutputId");

-- AddForeignKey
ALTER TABLE "notebook_faqs" ADD CONSTRAINT "notebook_faqs_notebookOutputId_fkey" FOREIGN KEY ("notebookOutputId") REFERENCES "notebook_outputs"("id") ON DELETE CASCADE ON UPDATE CASCADE;
