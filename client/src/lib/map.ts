export type Topic = { text: string; topics: Topic[] };

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** Models vary the field names, so accept the common ones and drop empty nodes. */
function toTopic(value: unknown, depth = 0): Topic | null {
  if (typeof value === "string") return value.trim() ? { text: value.trim(), topics: [] } : null;
  if (!isRecord(value) || depth > 12) return null;
  const text = [value.text, value.title, value.name, value.label].find((field) => typeof field === "string" && field.trim());
  const nested = [value.nodes, value.children, value.topics].find(Array.isArray) ?? [];
  const topics = nested.map((item) => toTopic(item, depth + 1)).filter((topic) => topic !== null);
  if (typeof text !== "string") return topics.length === 1 ? topics[0]! : null;
  return { text: text.trim(), topics };
}

export function parseMap(json: string | null): Topic | null {
  if (!json) return null;
  try {
    const data: unknown = JSON.parse(json);
    return toTopic(isRecord(data) && data.mindmap ? data.mindmap : data);
  } catch {
    return null;
  }
}
