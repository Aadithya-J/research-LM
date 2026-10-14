import type { NextConfig } from "next";

export default {
  output: "standalone",
  outputFileTracingRoot: import.meta.dirname,
  poweredByHeader: false,
  // Uploads go through a server action. Files may be 10 MB, plus form overhead.
  experimental: { serverActions: { bodySizeLimit: "11mb" } },
} satisfies NextConfig;
