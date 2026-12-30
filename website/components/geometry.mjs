"use strict";
// Each row runs from tail to tip. Occupancy and hit testing share these grid coordinates.
const routes = [
  [
    [0, 0],
    [4, 0],
    [4, 1],
    [2, 1],
  ],
  [
    [6, 1],
    [6, 0],
    [11, 0],
  ],
  [
    [0, 1],
    [0, 3],
    [2, 3],
    [2, 2],
    [4, 2],
  ],
  [
    [5, 0],
    [5, 3],
    [8, 3],
    [8, 2],
    [10, 2],
  ],
  [
    [9, 4],
    [11, 4],
    [11, 1],
  ],
  [
    [1, 4],
    [0, 4],
    [0, 7],
  ],
  [
    [3, 3],
    [3, 5],
    [1, 5],
    [1, 7],
    [3, 7],
  ],
  [
    [2, 6],
    [4, 6],
    [4, 3],
  ],
  [
    [5, 4],
    [7, 4],
    [7, 5],
    [5, 5],
  ],
  [
    [8, 4],
    [8, 6],
    [5, 6],
    [5, 8],
  ],
  [
    [9, 5],
    [10, 5],
    [10, 7],
    [11, 7],
  ],
  [
    [6, 7],
    [9, 7],
    [9, 6],
  ],
  [
    [1, 9],
    [3, 9],
    [3, 8],
    [0, 8],
    [0, 10],
  ],
  [
    [4, 7],
    [4, 10],
    [1, 10],
  ],
  [
    [6, 8],
    [8, 8],
    [8, 10],
    [5, 10],
  ],
  [
    [9, 9],
    [9, 8],
    [11, 8],
    [11, 10],
    [9, 10],
  ],
];
const key = ([x, y]) => x + "," + y;
function geometry(points, id) {
  const cells = [points[0]];
  let dx, dy;
  for (let i = 1; i < points.length; i++) {
    let [x, y] = points[i - 1],
      [a, b] = points[i];
    dx = Math.sign(a - x);
    dy = Math.sign(b - y);
    while (x !== a || y !== b) cells.push([(x += dx), (y += dy)]);
  }
  const [x, y] = cells.at(-1),
    ray = [];
  for (
    let a = x + dx, b = y + dy;
    a >= 0 && b >= 0 && a <= 11 && b <= 10;
    a += dx, b += dy
  )
    ray.push(key([a, b]));
  return { id, cells: cells.map(key), ray, x, y, dx, dy, points };
}
export const pieces = routes.map(geometry);
export const free = (piece, active) =>
  !active.some(
    (other) =>
      other !== piece && other.cells.some((c) => piece.ray.includes(c)),
  );
