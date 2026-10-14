import "server-only";
import { randomUUID } from "node:crypto";
import { PutObjectCommand, S3Client } from "@aws-sdk/client-s3";
import { extensionOf, FILE_TYPES } from "~/lib/files";

function settings() {
  const env = process.env;
  if (!env.R2_ENDPOINT || !env.R2_ACCESS_KEY_ID || !env.R2_SECRET_ACCESS_KEY || !env.R2_BUCKET_NAME || !env.R2_PUBLIC_URL) {
    return null;
  }
  return {
    endpoint: env.R2_ENDPOINT,
    credentials: { accessKeyId: env.R2_ACCESS_KEY_ID, secretAccessKey: env.R2_SECRET_ACCESS_KEY },
    bucket: env.R2_BUCKET_NAME,
    publicUrl: env.R2_PUBLIC_URL.replace(/\/$/, ""),
  };
}

export const uploadsEnabled = () => settings() !== null;

const ownerPrefix = (ownerId: string) => `sources/${ownerId}/`;

/** True only for files this user uploaded through storeFile. */
export function isOwnUpload(ownerId: string, url: string) {
  const config = settings();
  return config !== null && url.startsWith(`${config.publicUrl}/${ownerPrefix(ownerId)}`);
}

export async function storeFile(ownerId: string, file: File): Promise<string> {
  const config = settings();
  if (!config) throw new Error("File storage is not configured");

  const extension = extensionOf(file.name);
  const key = `${ownerPrefix(ownerId)}${randomUUID()}.${extension}`;
  const s3 = new S3Client({ region: "auto", endpoint: config.endpoint, credentials: config.credentials });
  await s3.send(
    new PutObjectCommand({
      Bucket: config.bucket,
      Key: key,
      Body: new Uint8Array(await file.arrayBuffer()),
      ContentType: FILE_TYPES[extension],
    }),
  );
  return `${config.publicUrl}/${key}`;
}
