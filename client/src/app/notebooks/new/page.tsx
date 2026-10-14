import type { Metadata } from "next";
import { uploadsEnabled } from "~/server/storage";
import { Composer } from "./composer";

export const metadata: Metadata = { title: "New notebook" };

export default function NewNotebook() {
  return <Composer canUpload={uploadsEnabled()} />;
}
