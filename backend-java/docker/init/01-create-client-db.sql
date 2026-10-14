-- The Java service mirrors processing state while the Next.js BFF is being
-- migrated. Create its database on a fresh local Postgres volume; Prisma
-- owns the tables and migrations inside this database.
SELECT 'CREATE DATABASE researchlm_client'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'researchlm_client')\gexec
