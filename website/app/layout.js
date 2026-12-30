import "./style.css";
import { origin, live, title, description } from "./site";
export const metadata = {
  metadataBase: new URL(origin),
  title,
  description,
  icons: { icon: "/icon.png" },
  robots: { index: live, follow: true },
  openGraph: {
    type: "website",
    url: origin,
    siteName: "ArrowFlow 3D",
    title,
    description,
    images: [
      {
        url: "/share.png",
        width: 1200,
        height: 630,
        alt: "ArrowFlow 3D winding arrow puzzle",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title,
    description,
    images: ["/share.png"],
  },
};
export default function Layout({ children }) {
  return (
    <html lang="en">
      <head>
        <link
          rel="preload"
          href="/outfit-latin-wght-normal.woff2"
          as="font"
          type="font/woff2"
          crossOrigin="anonymous"
        />
      </head>
      <body>{children}</body>
    </html>
  );
}
