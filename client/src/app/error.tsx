"use client";

export default function ErrorPage({ reset }: { reset: () => void }) {
  return (
    <main className="mx-auto w-full max-w-[84rem] flex-1 px-4 py-16 sm:px-8">
      <h1 className="text-4xl font-bold tracking-tight">This page didn’t load</h1>
      <p className="mt-4 text-lg text-pencil">The database may be unavailable. Your notebooks are not affected.</p>
      <button className="btn btn-pen mt-8" onClick={reset}>
        Load it again
      </button>
    </main>
  );
}
