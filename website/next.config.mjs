import { fileURLToPath } from "node:url";
const root = fileURLToPath(new URL(".", import.meta.url));
export default {
  outputFileTracingRoot: root,
  turbopack: { root },
  output: "export",
  trailingSlash: true,
  images: { unoptimized: true },
  devIndicators: false,
};
