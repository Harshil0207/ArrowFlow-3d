import { origin, live } from "./site";
export const dynamic = "force-static";
export default function robots() {
  return {
    rules: { userAgent: "*", allow: "/" },
    sitemap: live ? origin + "/sitemap.xml" : undefined,
  };
}
