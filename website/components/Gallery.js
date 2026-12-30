"use client";
import { useRef, useState } from "react";

export default function Gallery({ images }) {
  const modal = useRef(null);
  const [index, select] = useState(0);
  const [file, label] = images[index];
  const move = (delta) =>
    select((i) => (i + delta + images.length) % images.length);
  return (
    <>
      <div className="gallery" data-reveal>
        {images.map(([src, alt], i) => (
          <button
            key={src}
            aria-label={"Enlarge " + alt}
            aria-haspopup="dialog"
            onClick={() => {
              select(i);
              modal.current.showModal();
            }}
          >
            <img loading="lazy" src={"/" + src + ".webp"} alt={alt} />
          </button>
        ))}
      </div>
      <dialog
        className="lightbox"
        aria-label="Gameplay screenshots"
        ref={modal}
        onClick={(e) => {
          if (e.target === modal.current) modal.current.close();
        }}
        onKeyDown={(e) => {
          if (e.key === "ArrowLeft") move(-1);
          if (e.key === "ArrowRight") move(1);
        }}
      >
        <figure>
          <button
            className="close"
            aria-label="Close screenshot"
            onClick={() => modal.current.close()}
          >
            ×
          </button>
          <img src={"/" + file + ".webp"} alt={label} loading="lazy" />
          <figcaption>
            <button aria-label="Previous screenshot" onClick={() => move(-1)}>
              ←
            </button>
            <span aria-live="polite">{label}</span>
            <button aria-label="Next screenshot" onClick={() => move(1)}>
              →
            </button>
          </figcaption>
        </figure>
      </dialog>
    </>
  );
}
