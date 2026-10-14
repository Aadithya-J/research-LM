# ResearchLM web app

The interface for ResearchLM: accounts, notebooks, sources and questions. The research itself runs in [`../backend-java`](../backend-java), which this app calls over HTTP.

## Run it

You need Node.js 22, pnpm 9, PostgreSQL and the Java backend.

```bash
pnpm install
cp .env.example .env   # then fill in the blanks
pnpm db:generate
pnpm db:migrate
pnpm dev
```

## How it fits together

1. `src/server/actions.ts` saves a notebook and asks the backend to research it.
2. The backend writes its progress and results into the `notebook` and `notebook_answer` tables of this app's database.
3. The notebook page refreshes every few seconds until the work is finished.

If you rename a column in `prisma/schema.prisma`, update the SQL in `backend-java/src/main/java/com/researchlm/integration/client` too.

| Folder | Contents |
| --- | --- |
| `src/app` | Pages |
| `src/components` | Interface pieces, with the notebook page's in `notebook/` |
| `src/server` | Database, sign-in, backend client, file storage and form actions |
| `src/lib` | Small helpers shared by the browser and the server |
| `prisma` | Database schema and migrations |

## Checks

```bash
pnpm lint
pnpm typecheck
pnpm build
```
