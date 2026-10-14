import { auth } from "@/lib/auth";
import { headers } from "next/headers";
import { redirect } from "next/navigation";
import { prisma } from "@/lib/prisma";
import { NotebookList } from "@/components/notebook/notebook-list";

export default async function DashboardPage() {
  const session = await auth.api.getSession({
    headers: await headers(),
  });

  if (!session) {
    redirect("/auth");
  }

  const notebooks = await prisma.notebook.findMany({
    where: {
      userId: session.user.id,
    },
    include: {
      processingStatus: true,
      sources: true,
    },
    orderBy: {
      createdAt: "desc",
    },
  });

  return (
    <div className="mx-auto max-w-7xl px-5 py-8 sm:px-8 sm:py-12">
      <div className="mx-auto max-w-7xl">
        <NotebookList notebooks={notebooks} userName={session.user.name || session.user.email} />
      </div>
    </div>
  );
}
