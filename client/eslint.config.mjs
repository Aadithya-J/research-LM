import { FlatCompat } from "@eslint/eslintrc";

const legacy = new FlatCompat({ baseDirectory: import.meta.dirname });

const config = [
  { ignores: [".next/", "next-env.d.ts"] },
  ...legacy.extends("next/core-web-vitals", "next/typescript"),
];

export default config;
