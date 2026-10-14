import type { Topic } from "~/lib/map";

/** The map as a foldable outline: works by keyboard, on phones and in print. */
export function TopicMap({ root }: { root: Topic }) {
  return (
    <div>
      <p className="inline-block rounded-md bg-ink px-4 py-2.5 text-lg font-bold text-sheet">{root.text}</p>
      <Branch topics={root.topics} depth={0} />
    </div>
  );
}

function Branch({ topics, depth }: { topics: Topic[]; depth: number }) {
  if (!topics.length) return null;
  return (
    <ul className="branch">
      {topics.map((topic, index) => (
        <li key={index}>
          {topic.topics.length ? (
            <details open={depth < 1}>
              <summary className="w-fit list-none py-1.5 font-semibold [&::-webkit-details-marker]:hidden">
                {topic.text}
                <span className="ml-2 rounded-full bg-desk px-2 py-0.5 text-sm font-semibold text-pencil">
                  {topic.topics.length}
                </span>
              </summary>
              <Branch topics={topic.topics} depth={depth + 1} />
            </details>
          ) : (
            <p className="py-1.5 [overflow-wrap:anywhere]">{topic.text}</p>
          )}
        </li>
      ))}
    </ul>
  );
}
