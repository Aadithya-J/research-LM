import Link from "next/link";
import { TopBar } from "~/components/top-bar";

export default function NotFound() {
  return (
    <>
      <TopBar />
      <main className="mx-auto w-full max-w-[84rem] flex-1 px-4 py-16 sm:px-8">
        <h1 className="text-4xl font-bold tracking-tight">There’s nothing at this address</h1>
        <p className="mt-4 text-lg text-pencil">The notebook may have been deleted, or it belongs to another account.</p>
        <Link href="/notebooks" className="btn btn-pen mt-8">
          Go to your notebooks
        </Link>
      </main>
    </>
  );
}
