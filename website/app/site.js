export const origin = new URL(process.env.SITE_URL || "http://localhost:3000")
  .origin;
export const live = !!process.env.SITE_URL;
export const store = process.env.PLAY_STORE_URL || "";
if (
  store &&
  (new URL(store).origin !== "https://play.google.com" ||
    new URL(store).pathname != "/store/apps/details" ||
    new URL(store).searchParams.get("id") !== "dev.arrowflow")
)
  throw Error("Expected a Google Play listing for dev.arrowflow");
export const title = "ArrowFlow 3D – Offline Arrow Puzzle Game for Android";
export const description =
  "Play an ArrowFlow 3D puzzle in your browser. Find clear exits, free winding arrows and explore four offline Android game modes and ten daily challenges.";
export const email = "harshilgohil2703@gmail.com";
export const questions = [
  [
    "What is ArrowFlow 3D?",
    "ArrowFlow 3D is an offline puzzle game for Android. Tap an arrow with a clear exit to slide it off the board. Each arrow you remove opens up new moves. Clear the board to win.",
  ],
  [
    "How do I know which arrows can move?",
    "Look straight ahead from the arrowhead to the edge of the board. If another path crosses that line, clear it first. In the demo, use Hint to highlight a free arrow.",
  ],
  [
    "Does it work without Wi-Fi?",
    "Yes. The Android game works offline, including daily challenges and seasonal events. No account is required. Your progress stays on your device.",
  ],
  [
    "What happens if I lose all three hearts?",
    "You can retry immediately with three fresh hearts in Classic. For unlimited lives, play Zen mode.",
  ],
  [
    "Can I change the controls and effects?",
    "Pinch to zoom on dense boards and use the ruler to see exit lanes. In Settings, adjust graphics quality, turn sound or haptics on and off, or reduce motion.",
  ],
  [
    "Which phones are supported?",
    "ArrowFlow 3D runs on Android 8.0 and newer. The single-board web demo also works in mobile and desktop browsers. It does not transfer progress to Android.",
  ],
];
