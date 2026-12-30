"use client";
import { useState, useRef, useEffect } from "react";
import { pieces, free } from "./geometry.mjs";

function Route({ piece: p, selected, blocked, leaving, choose, finish }) {
  const group = useRef();
  const { x, y, dx, dy, id } = p;
  const direction = dx ? (dx > 0 ? "right" : "left") : dy > 0 ? "down" : "up";
  const d = "M" + p.points.join("L"),
    a = x - 0.28 * dx,
    b = y - 0.28 * dy;
  const length = p.cells.length - 1;
  const exit = dx > 0 ? 12 - x : dx < 0 ? x + 1 : dy > 0 ? 11 - y : y + 1;
  useEffect(() => {
    if (!leaving) return;
    const el = group.current,
      line = el.querySelector(".ink");
    let raf;
    const start = performance.now();
    function frame(now) {
      const t = Math.min(1, (now - start) / 490),
        dist = (length + exit) * t * t * (2 - t);
      line.style.strokeDashoffset = -dist;
      el.lastChild.setAttribute(
        "transform",
        "translate(" + [dx * dist, dy * dist] + ")",
      );
      if (t < 1) raf = requestAnimationFrame(frame);
      else finish();
    }
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) finish();
    else raf = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(raf);
  }, [leaving]);
  return (
    <g
      ref={group}
      role="button"
      tabIndex={leaving ? -1 : 0}
      aria-disabled={leaving}
      aria-label={
        "Arrow " + (id + 1) + ", " + direction + (selected ? ", suggested" : "")
      }
      className={blocked ? "wrong" : selected ? "suggested" : ""}
      onClick={() => choose(p)}
      onKeyDown={(e) => {
        if (e.key === "Enter" || e.key === " ") {
          e.preventDefault();
          if (!e.repeat) choose(p);
        }
      }}
    >
      <path
        className="hit"
        d={d}
        strokeWidth=".94"
        strokeLinecap="round"
        fill="none"
      />
      <path
        className="ink"
        d={d + (leaving ? "l" + [dx * exit, dy * exit] : "")}
        fill="none"
        stroke="currentColor"
        strokeWidth=".176"
        strokeLinecap="round"
        strokeLinejoin="round"
        strokeDasharray={
          leaving ? length + " " + (length + exit + 2) : undefined
        }
      />
      <path
        fill="currentColor"
        d={
          "M" +
          [x + 0.36 * dx, y + 0.36 * dy] +
          "L" +
          [a + 0.32 * dy, b - 0.32 * dx] +
          "L" +
          [a - 0.32 * dy, b + 0.32 * dx] +
          "Z"
        }
      />
    </g>
  );
}
export default function Board() {
  const [active, set] = useState(pieces),
    [hearts, life] = useState(3),
    [lit, light] = useState(1),
    [bad, warn] = useState(null),
    [out, fly] = useState(null),
    [round, reset] = useState(0);
  const [note, say] = useState("Tap an arrow to start");
  const timer = useRef(),
    board = useRef(),
    again = useRef();
  const done = !active.length || !hearts;
  useEffect(() => () => clearTimeout(timer.current), []);
  useEffect(() => {
    if (done) again.current.focus({ preventScroll: true });
  }, [done]);
  function restart() {
    set(pieces);
    life(3);
    light(1);
    warn(null);
    fly(null);
    reset((r) => r + 1);
    say("Tap an arrow to start");
  }
  function hint() {
    if (done) restart();
    const all = done ? pieces : active;
    const p = all.find((piece) => free(piece, all));
    light(p.id);
    warn(null);
    say("The blue arrow is free");
    requestAnimationFrame(() =>
      board.current
        ?.querySelector(".suggested")
        ?.focus({ preventScroll: true }),
    );
  }
  function choose(p) {
    if (done || out !== null) return;
    light(null);
    warn(null);
    if (!free(p, active)) {
      life(hearts - 1);
      warn(p.id);
      say("Blocked! Try a different exit.");
      clearTimeout(timer.current);
      timer.current = setTimeout(() => warn(null), 420);
    } else {
      fly(p.id);
      say("Clear path!");
    }
  }
  function finish(p) {
    const left = active.filter((a) => a !== p);
    const focused = board.current.querySelector("g[role=button]:focus");
    if (left.length && focused) {
      const next = left.find((a) => a.id > p.id) || left[0];
      board.current
        .querySelectorAll("g[role=button]")
        [active.indexOf(next)].focus({ preventScroll: true });
    }
    set(left);
    fly(null);
    say(left.length + " " + (left.length === 1 ? "arrow" : "arrows") + " left");
  }
  return (
    <div
      className="board"
      id="demo"
      aria-label="ArrowFlow practice puzzle"
      role="region"
      tabIndex="-1"
    >
      <div className="hud">
        <strong>
          <span aria-hidden="true">↗</span> {active.length} left
        </strong>
        <div className="hearts" role="img" aria-label={hearts + " hearts left"}>
          {[0, 1, 2].map((i) => (
            <svg
              key={i}
              viewBox="0 0 24 24"
              width="24"
              height="24"
              aria-hidden="true"
            >
              <path
                fill={i < hearts ? "#ff475d" : "#dce4f2"}
                d="M12 22 3 13C-4 6 6-2 12 5 18-2 28 6 21 13Z"
              />
            </svg>
          ))}
        </div>
        <button aria-label="Restart puzzle" onClick={restart}>
          <svg
            viewBox="0 0 24 24"
            width="22"
            height="22"
            fill="none"
            stroke="currentColor"
            strokeWidth="2.3"
            strokeLinecap="round"
            strokeLinejoin="round"
          >
            <path d="M3 4v6h6M4 9a9 9 0 1 1 0 7" />
          </svg>
        </button>
      </div>
      <div className="field">
        <svg
          key={round}
          ref={board}
          viewBox="-.8 -.8 12.6 11.6"
          aria-label="Select an arrow"
          className="grid"
          inert={done}
        >
          <defs>
            <pattern
              id="dots"
              width="1"
              height="1"
              x="-.5"
              y="-.5"
              patternUnits="userSpaceOnUse"
            >
              <circle cx=".5" cy=".5" r=".042" fill="#b1c6ec" />
            </pattern>
          </defs>
          <rect width="12" height="11" x="-.5" y="-.5" fill="url(#dots)" />
          {active.map((p) => (
            <Route
              key={p.id}
              piece={p}
              selected={lit === p.id}
              blocked={bad === p.id}
              leaving={out === p.id}
              choose={choose}
              finish={() => finish(p)}
            />
          ))}
        </svg>
        {done && (
          <div className="result">
            <h3>{hearts ? "Board cleared!" : "Out of hearts"}</h3>
            <button ref={again} className="button" onClick={restart}>
              Play again ↻
            </button>
          </div>
        )}
      </div>
      <div className="status">
        <span role="status">
          {done
            ? hearts
              ? "All 16 arrows escaped!"
              : "Retry with three hearts"
            : note}
        </span>
        <button disabled={done || out !== null} onClick={hint}>
          <svg
            viewBox="0 0 24 24"
            width="20"
            height="20"
            fill="none"
            stroke="currentColor"
            strokeWidth="2.1"
            strokeLinecap="round"
          >
            <path d="M9 17c0-4-4-4-4-9a7 7 0 0 1 14 0c0 5-4 5-4 9ZM10 21h4" />
          </svg>{" "}
          Hint
        </button>
      </div>
    </div>
  );
}
