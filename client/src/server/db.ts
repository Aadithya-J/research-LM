import "server-only";
import { PrismaClient } from "@prisma/client";

const cache = globalThis as { __db?: PrismaClient };

export const db = cache.__db ?? new PrismaClient();

// Hot reload re-evaluates modules; reuse one connection pool in development.
if (process.env.NODE_ENV === "development") cache.__db = db;
