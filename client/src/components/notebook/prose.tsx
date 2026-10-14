import Markdown from "react-markdown";
import remarkGfm from "remark-gfm";

export function Prose({ children, small }: { children: string; small?: boolean }) {
  return (
    <div className={small ? "reading reading-small" : "reading max-w-[42rem]"}>
      <Markdown
        remarkPlugins={[remarkGfm]}
        components={{
          a: ({ href, children }) => (
            <a href={href} target="_blank" rel="noreferrer">
              {children}
            </a>
          ),
          table: ({ children }) => (
            <div className="wide">
              <table>{children}</table>
            </div>
          ),
        }}
      >
        {children}
      </Markdown>
    </div>
  );
}
