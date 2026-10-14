const relative = new Intl.RelativeTimeFormat("en", { numeric: "auto" });
const STEPS = [
  ["day", 86_400],
  ["hour", 3_600],
  ["minute", 60],
] as const;

/** "3 hours ago" for the last week, then a plain date. */
export function when(date: Date): string {
  const seconds = (date.getTime() - Date.now()) / 1000;
  if (seconds < -7 * 86_400) {
    return date.toLocaleDateString("en", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
  }
  for (const [unit, length] of STEPS) {
    if (-seconds >= length) return relative.format(Math.trunc(seconds / length), unit);
  }
  return "just now";
}
