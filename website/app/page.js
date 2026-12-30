import Gallery from "../components/Gallery";
import Board from "../components/Board";
import Shapes from "../components/Shapes";
import { Brand, Header, PlayLink, Effects } from "../components/Controls";
import { Floaters, Diagram } from "../components/Art";
import { origin, store, description, email, questions } from "./site";
export const metadata = { alternates: { canonical: "/" } };
const steps = [
  [
    "Follow the tip",
    "Look straight ahead from the arrowhead to the edge. The bends behind it don’t change its direction.",
  ],
  [
    "Check for blockers",
    "Any path in the way? Move that arrow first. A blocked tap costs one of your three hearts.",
  ],
  [
    "Tap to escape",
    "Tap anywhere on a free path. Watch it slide out, then check which exits just opened.",
  ],
];
const gallery = [
  ["phase18home", "Chapter selection and level progress"],
  ["woven29", "Level 29 winding arrow puzzle"],
  ["modes17", "Game modes on Android"],
  ["weekly18", "Weekly missions and daily gifts"],
];
const schema = {
  "@context": "https://schema.org",
  "@graph": [
    {
      "@type": ["VideoGame", "MobileApplication"],
      name: "ArrowFlow 3D",
      url: origin + "/",
      description,
      applicationCategory: "GameApplication",
      operatingSystem: "Android 8.0 or later",
      gamePlatform: "Android",
      genre: "Puzzle",
      image: origin + "/share.png",
      screenshot: gallery.map(([file]) => origin + "/" + file + ".webp"),
      ...(store ? { downloadUrl: store } : {}),
    },
    {
      "@type": "FAQPage",
      mainEntity: questions.map(([name, text]) => ({
        "@type": "Question",
        name,
        acceptedAnswer: { "@type": "Answer", text },
      })),
    },
  ],
};
export default function Home() {
  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{
          __html: JSON.stringify(schema).replace(/</g, "\\u003c"),
        }}
      />
      <a className="skip" href="#main">
        Skip to game
      </a>
      <div className="sky">
        <Header available={!!store} />
        <main id="main">
          <section className="hero wrap">
            <div className="intro">
              <h1>
                Find the
                <br />
                <em>
                  free path.
                  <svg viewBox="0 0 350 26" aria-hidden="true">
                    <path
                      d="M5 20Q151 -5 344 14"
                      stroke="#36d7b1"
                      fill="none"
                      strokeWidth="9"
                      strokeLinecap="round"
                    />
                  </svg>
                </em>
              </h1>
              <p>
                Tap an arrow with a clear path to the edge. You have three
                hearts.
              </p>
              <div className="actions">
                <a className="button" href="#demo">
                  <svg
                    width="19"
                    height="20"
                    viewBox="0 0 20 20"
                    aria-hidden="true"
                  >
                    <path
                      d="M3 3 Q3 0 6 2 L18 9 Q20 10 18 11 L6 18 Q3 20 3 17Z"
                      fill="currentColor"
                    />
                  </svg>{" "}
                  Play demo
                </a>
                <PlayLink url={store} />
              </div>
              <div className="meta">
                <span>Offline play</span>
                <span>No sign-in</span>
                <span>Android 8.0+</span>
              </div>
            </div>
            <div className="stage">
              <Board />
              <Floaters />
            </div>
          </section>
          <section id="how" className="wrap section" data-reveal>
            <h2>How to play</h2>
            <ol>
              {steps.map(([name, copy], i) => (
                <li key={name}>
                  <Diagram i={i} />
                  <h3>{name}</h3>
                  <p>{copy}</p>
                </li>
              ))}
            </ol>
          </section>
          <section id="levels">
            <div className="wrap section">
              <Shapes />
              <div className="progress" data-reveal>
                <h2>
                  From keys
                  <br />
                  to portals.
                </h2>
                <div>
                  <p>
                    Each Classic chapter has 100 levels. Unlock the next chapter
                    by clearing the last board. The puzzles grow denser as you
                    go.
                  </p>
                  <dl>
                    {[
                      ["Level 15", "Find the gold key to open a lock."],
                      [
                        "Level 35",
                        "Choose which end of a double arrow to use.",
                      ],
                      ["Level 50", "Clear two linked paths in a single move."],
                      [
                        "Level 100",
                        "Combine locks, ice, portals and rotating exits.",
                      ],
                    ].map(([level, text]) => (
                      <div key={level}>
                        <dt>{level}</dt>
                        <dd>{text}</dd>
                      </div>
                    ))}
                  </dl>
                </div>
              </div>
            </div>
          </section>
          <section className="daily">
            <div className="wrap" data-reveal>
              <div>
                <h2>
                  10 new challenges
                  <br />
                  every day.
                </h2>
                <p>
                  Start with an easy board and work up to an expert puzzle with
                  no hints, mistakes or undo. The set refreshes at midnight UTC,
                  even offline.
                </p>
              </div>
              <div className="days" aria-hidden="true">
                {Array.from({ length: 10 }, (_, i) => (
                  <span key={i}>{i < 4 ? "✓" : i + 1}</span>
                ))}
              </div>
            </div>
          </section>
          <section id="gallery" className="wrap section">
            <h2>Inside ArrowFlow 3D</h2>
            <p>
              Play through Classic, relax with unlimited lives in Zen, race the
              clock in Time Attack or carry your hearts from board to board in
              Survival.
            </p>
            <Gallery images={gallery} />
            <div className="custom">
              <h3>Make it yours</h3>
              <p>
                Pinch to zoom into a crowded maze. Switch on the ruler to trace
                exit lanes. Adjust graphics, sound, haptics and motion in
                Settings.
              </p>
            </div>
          </section>
          <section id="faq" className="wrap section" data-reveal>
            <h2>
              Questions
              <br />
              about the game
            </h2>
            <div>
              {questions.map(([q, a]) => (
                <details key={q}>
                  <summary>{q}</summary>
                  <p>{a}</p>
                </details>
              ))}
            </div>
          </section>
          <section id="download">
            <img src="/icon.png" alt="" width="80" height="80" loading="lazy" />
            <h2>Ready to clear the board?</h2>
            <p>
              {store
                ? "Get ArrowFlow 3D for Android."
                : "Try the web puzzle while we prepare the Android release."}
            </p>
            <div className="actions">
              <PlayLink url={store} />
              <a className="button" href="#demo">
                Play demo ↑
              </a>
            </div>
          </section>
        </main>
      </div>
      <footer className="wrap">
        <Brand />
        <a href="/privacy/">Privacy policy</a>
        <a href={"mailto:" + email}>Contact</a>
        <a href="https://github.com/Harshil0207/ArrowFlow-3d">GitHub ↗</a>
      </footer>
      <Effects />
    </>
  );
}
