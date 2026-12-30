"use client";
import { useState } from "react";
const layouts = [
  [
    "Heart",
    "woven6",
    "Read the two lobes separately. An exit on one side can free an arrow on the other.",
  ],
  [
    "Star",
    "star15",
    "Trace the tips of the star. Narrow points hide long paths back into the centre.",
  ],
  [
    "Phoenix",
    "phoenix295",
    "Follow the wings to the centre. At Level 295, the gaps between feathers matter as much as the arrows.",
  ],
];
export default function Shapes() {
  const [index, change] = useState(0);
  const [name, image, copy] = layouts[index];
  return (
    <div className="shapes">
      <div className="cutout">
        <img
          key={name}
          loading="lazy"
          src={"/" + image + ".webp"}
          alt={name + " silhouette made from winding arrow paths"}
        />
      </div>
      <div>
        <h2>
          See the shape.
          <br />
          Solve the maze.
        </h2>
        <p>
          In Classic, the arrows themselves form the picture. Switch boards to
          see how the paths fit together.
        </p>
        <div className="tabs">
          {layouts.map(([label], i) => (
            <button
              key={label}
              aria-pressed={i === index}
              onClick={() => change(i)}
            >
              {label}
            </button>
          ))}
        </div>
        <p className="caption" aria-live="polite">
          {copy}
        </p>
      </div>
    </div>
  );
}
