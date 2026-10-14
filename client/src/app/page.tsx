import Link from "next/link";
import { TopBar } from "~/components/top-bar";
import { SITE } from "~/lib/site";
import { currentUser } from "~/server/auth";

const OUTPUTS = [
  ["Brief", "A written summary of everything you added, in plain paragraphs you can copy."],
  ["Questions", "The things a reader is likely to ask, already answered."],
  ["Map", "The topics and how they connect, as an outline you can fold open."],
  ["Listen", "A spoken version of the brief for when you are away from the screen."],
] as const;

export default async function Home() {
  const user = await currentUser();
  const start = user ? "/notebooks" : "/sign-in?new";

  return (
    <>
      <TopBar>
        <Link href={user ? "/notebooks" : "/sign-in"} className="btn btn-quiet">
          {user ? "Your notebooks" : "Sign in"}
        </Link>
      </TopBar>

      <main className="mx-auto w-full max-w-[84rem] flex-1 px-4 sm:px-8">
        <section className="grid items-center gap-12 py-12 lg:grid-cols-[1fr_1.1fr] lg:gap-16 lg:py-20">
          <div>
            <h1 className="text-[clamp(2.75rem,6.5vw,5rem)] font-bold leading-[1.12] tracking-[-0.035em]">
              Ask your reading <span className="marked">a question</span>
            </h1>
            <p className="mt-6 max-w-[34rem] text-lg leading-relaxed text-pencil">{SITE.summary}</p>
            <Link href={start} className="btn btn-pen mt-8 min-h-12 px-6">
              {user ? "Open your notebooks" : "Start a notebook"}
            </Link>
          </div>
          <Specimen />
        </section>

        <section className="border-t border-rule py-14">
          <h2 className="text-2xl font-bold tracking-tight">What a notebook gives you</h2>
          <dl className="mt-8 grid gap-x-10 gap-y-8 sm:grid-cols-2 lg:grid-cols-4">
            {OUTPUTS.map(([name, detail]) => (
              <div key={name}>
                <dt className="font-bold">{name}</dt>
                <dd className="mt-1.5 leading-relaxed text-pencil">{detail}</dd>
              </div>
            ))}
          </dl>
        </section>
      </main>

      <footer className="mx-auto flex w-full max-w-[84rem] flex-wrap justify-between gap-x-6 gap-y-2 border-t border-rule px-4 py-6 text-sm text-pencil sm:px-8">
        <p>Built by {SITE.author}. Answers are AI-generated, so check anything important.</p>
        <a href={SITE.repository} className="underline underline-offset-3 hover:text-ink">
          Source on GitHub
        </a>
      </footer>
    </>
  );
}

/** A worked example: one page of reading, one question, one answer. */
function Specimen() {
  return (
    <figure className="relative pb-6 sm:pb-36">
      <div className="rounded-sm bg-sheet px-6 py-8 shadow-[0_1px_2px_rgb(22_32_43/.12),0_18px_40px_-18px_rgb(22_32_43/.28)] sm:mr-16 sm:px-10">
        <p className="text-sm font-semibold text-pencil">notes-on-sleep.pdf</p>
        <p className="mt-4 font-read text-lg leading-[1.75]">
          Participants learned forty word pairs in the evening. Half slept, half stayed awake, and both groups were
          tested twelve hours later.{" "}
          <span className="marked">Those who slept recalled more pairs than those who did not</span>, even
          after a second night of rest for everyone. The authors note the sample was small.
        </p>
      </div>
      <figcaption className="mt-4 rounded-md border border-rule bg-sheet p-5 sm:absolute sm:bottom-0 sm:right-0 sm:mt-0 sm:w-80">
        <p className="font-semibold text-pen">Did sleep help people remember?</p>
        <p className="mt-2 leading-relaxed">
          Yes, in this study. The group that slept recalled more word pairs, though the authors warn the sample was
          small.
        </p>
        <p className="mt-3 text-sm text-pencil">Example notebook</p>
      </figcaption>
    </figure>
  );
}
