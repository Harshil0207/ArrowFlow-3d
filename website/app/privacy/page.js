import { Brand } from "../../components/Controls";
import { email } from "../site";
export const metadata = {
  title: "Privacy policy | ArrowFlow 3D",
  description:
    "How the ArrowFlow 3D website and Android game handle game saves, device data and support requests.",
  alternates: { canonical: "/privacy/" },
  openGraph: { url: "/privacy/", title: "ArrowFlow 3D privacy policy" },
};
export default function Privacy() {
  return (
    <main className="policy">
      <Brand />
      <h1>Privacy policy</h1>
      <p>
        The ArrowFlow 3D website and Android puzzle game are intended for
        players aged 13 and up.
      </p>
      <h2>Website and demo</h2>
      <p>
        The demo keeps your board in memory until you reload or leave. This site
        uses no advertising cookies or analytics scripts. Its host may process
        normal web requests, including your IP address, to deliver the pages.
      </p>
      <h2>Android game</h2>
      <p>
        No account is required. Core gameplay works offline. Optional rewarded ads from Google AdMob require internet access. Google collects and shares IP addresses (which may indicate approximate location), device and account identifiers including advertising IDs, interaction information and diagnostics for advertising, analytics and fraud prevention. Available privacy choices appear in Settings. See https://policies.google.com/technologies/partner-sites. Settings, progress, statistics,
        playtime, lives, hints, coins, achievements and reward records stay in
        private app storage. Timed rewards use the device clock.
      </p>
      <h2>Deleting your data</h2>
      <p>
        Clearing app storage or uninstalling the game removes your local
        progress. There is no cloud save and we cannot restore it remotely.
      </p>
      <h2>External services and support</h2>
      <p>
        Google Play, Android, GitHub and email providers handle their own
        services. If you email us, we use your address and message to respond.
        We keep correspondence only as needed for support or legal obligations.
      </p>
      <p>
        Send questions or deletion requests to{" "}
        <a href={"mailto:" + email}>{email}</a>.
      </p>
      <a href="/">← Back to the puzzle</a>
    </main>
  );
}
