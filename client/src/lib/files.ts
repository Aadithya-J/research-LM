const OFFICE = "application/vnd.openxmlformats-officedocument";

/** Formats the backend can extract text from. */
export const FILE_TYPES: Record<string, string> = {
  pdf: "application/pdf",
  docx: `${OFFICE}.wordprocessingml.document`,
  pptx: `${OFFICE}.presentationml.presentation`,
  xlsx: `${OFFICE}.spreadsheetml.sheet`,
};

export const MAX_FILE_BYTES = 10 * 1024 * 1024;

export const extensionOf = (name: string) => name.split(".").pop()?.toLowerCase() ?? "";

/** Returns a message explaining why the file cannot be used, or null if it can. */
export function fileProblem(file: File): string | null {
  if (!(extensionOf(file.name) in FILE_TYPES)) return `${file.name}: use a PDF, DOCX, PPTX or XLSX file.`;
  if (file.size > MAX_FILE_BYTES) return `${file.name}: files can be up to 10 MB.`;
  if (file.size === 0) return `${file.name} is empty.`;
  return null;
}
