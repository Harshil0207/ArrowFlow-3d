"use client";
import { useState, useRef, useEffect } from "react";
import { animate, inView, scroll } from "motion";
export function Brand() {
  return (
    <a className="brand" href="/">
      <img src="/icon.png" alt="" width="44" height="44" />
      ArrowFlow <b>3D</b>
    </a>
  );
}
export function PlayLink({ url }) {
  const dialog = useRef(null);
  const label = (
    <>
      <svg width="28" height="30" viewBox="0 0 26 29" aria-hidden="true">
        <path fill="#4dd9ff" d="M1 1L15 14.5 1 28Z" />
        <path fill="#5ce59c" d="M1 1Q2 0 4 1L20 10 15 15Z" />
        <path fill="#ff5661" d="M1 28Q2 29 4 28L20 19 15 14Z" />
        <path fill="#ffca44" d="M15 14.5L20 10 25 13Q27 14.5 25 16L20 19Z" />
      </svg>
      <span>
        <small>{url ? "Get it on" : "Coming soon to"}</small>Google Play
      </span>
    </>
  );
  return url ? (
    <a className="store" href={url}>
      {label}
    </a>
  ) : (
    <>
      <button
        className="store pending"
        onClick={() => dialog.current.showModal()}
        aria-haspopup="dialog"
      >
        {label}
      </button>
      <dialog
        ref={dialog}
        aria-label="Android availability"
        onClick={(e) => {
          if (e.target === dialog.current) dialog.current.close();
        }}
      >
        <div>
          <button
            className="close"
            aria-label="Close"
            onClick={() => dialog.current.close()}
          >
            ×
          </button>
          <h3>Coming to Android</h3>
          <p>
            The Google Play link isn’t available yet. You can play a full
            practice board right here.
          </p>
          <a
            className="button"
            href="#demo"
            onClick={() => dialog.current.close()}
          >
            Try the puzzle →
          </a>
        </div>
      </dialog>
    </>
  );
}
export function Header({ available }) {
  const [open, setOpen] = useState(false),
    toggle = useRef();
  return (
    <header
      className="wrap"
      onKeyDown={(e) => {
        if (e.key === "Escape") {
          setOpen(false);
          toggle.current.focus();
        }
      }}
    >
      <Brand />
      <nav
        id="links"
        className={open ? "shown" : ""}
        onClick={() => setOpen(false)}
      >
        <a href="#how">How to play</a>
        <a href="#levels">Levels</a>
        <a href="#gallery">Screenshots</a>
        <a href="#faq">FAQ</a>
      </nav>
      <a
        className="navplay"
        href={available ? "#download" : "#demo"}
        onClick={() => setOpen(false)}
      >
        {available ? "Get the game" : "Play demo"} <span>↗</span>
      </a>
      <button
        className="toggle"
        ref={toggle}
        aria-label="Navigation menu"
        aria-controls="links"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
      >
        {open ? "×" : "☰"}
      </button>
    </header>
  );
}
export function Effects() {
  useEffect(() => {
    const media = matchMedia("(prefers-reduced-motion: reduce)");
    let stop = () => {};
    function setup() {
      stop();
      if (media.matches) return;
      const reveal = inView("[data-reveal]", (element) => {
        animate(
          element,
          {
            opacity: [0.35, 1],
            transform: ["translateY(28px)", "translateY(0)"],
          },
          { duration: 0.62, ease: [0.2, 0.8, 0.2, 1] },
        );
      });
      const floating = document.querySelector(".floaters");
      const off = scroll(
        animate(
          floating,
          { transform: ["translateY(0)", "translateY(82px)"] },
          { ease: "linear" },
        ),
        {
          target: document.querySelector(".hero"),
          offset: ["start start", "end start"],
        },
      );
      stop = () => {
        reveal();
        off();
      };
    }
    setup();
    media.addEventListener("change", setup);
    return () => {
      stop();
      media.removeEventListener("change", setup);
    };
  }, []);
  return null;
}
