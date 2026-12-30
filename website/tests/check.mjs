import { chromium } from "playwright-core";
import sharp from "sharp";
import assert from "node:assert/strict";
import { createServer } from "node:http";
import fs from "node:fs";
import { resolve, sep } from "node:path";
import { pieces, free } from "../components/geometry.mjs";
const root = resolve("out");
const types = {
  html: "text/html",
  js: "text/javascript",
  txt: "text/plain",
  css: "text/css",
  woff2: "font/woff2",
  webp: "image/webp",
  png: "image/png",
  xml: "application/xml",
};
const server = createServer((req, res) => {
  const path = new URL(req.url, "http://localhost").pathname;
  const file = resolve(
    root,
    "." + path + (path.endsWith("/") ? "index.html" : ""),
  );
  if (
    !file.startsWith(root + sep) ||
    !fs.existsSync(file) ||
    !fs.statSync(file).isFile()
  ) {
    res.writeHead(404, { "Content-Type": "text/html" });
    fs.createReadStream(root + "/404.html").pipe(res);
    return;
  }
  res.setHeader(
    "Content-Type",
    types[file.split(".").at(-1)] || "application/octet-stream",
  );
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const url = "http://127.0.0.1:" + server.address().port;
fs.mkdirSync("reports", { recursive: true });
const errors = [];
let browser;
try {
  browser = await chromium.launch({ channel: "chrome", headless: true });
  const phone = await browser.newPage({
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
  });
  await phone.addInitScript(() => {
    window.vitals = { lcp: 0, cls: 0 };
    new PerformanceObserver((entries) => {
      window.vitals.lcp = entries.getEntries().at(-1).startTime;
    }).observe({ type: "largest-contentful-paint", buffered: true });
    new PerformanceObserver((entries) => {
      for (const e of entries.getEntries())
        if (!e.hadRecentInput) window.vitals.cls += e.value;
    }).observe({ type: "layout-shift", buffered: true });
  });
  await phone.goto(url, { waitUntil: "networkidle" });
  console.log(
    "Local mobile sample (ms, score)",
    await phone.evaluate(() => window.vitals),
  );
  await phone.locator(".hero .actions > .button").tap();
  const first = phone.locator(".suggested .ink");
  await phone.waitForTimeout(1000);
  const point = await first.evaluate((p) => {
    const tip = p
      .getPointAtLength(p.getTotalLength() - 0.3)
      .matrixTransform(p.getScreenCTM());
    return [tip.x, tip.y];
  });
  await phone.touchscreen.tap(...point);
  await phone
    .locator(".hud strong")
    .filter({ hasText: "15 left" })
    .waitFor({ timeout: 3500 });
  await phone.close();
  const page = await browser.newPage({ reducedMotion: "reduce" });
  page.setDefaultTimeout(4500);
  page.on("pageerror", (e) => {
    errors.push(e.message);
    console.log(e.message);
  });
  page.on("response", (r) => {
    if (r.status() >= 400) errors.push(r.url());
  });
  for (const path of ["/privacy/", "/robots.txt", "/sitemap.xml", "/share.png"])
    assert.equal((await fetch(url + path)).status, 200);
  assert.equal((await fetch(url + "/absent/")).status, 404);
  await page.goto(url, { waitUntil: "networkidle" });
  const origin = process.env.SITE_URL || "http://localhost:3000";
  assert.equal(
    await page.locator("link[rel=canonical]").getAttribute("href"),
    origin + "/",
  );
  assert.match(
    await page.locator("meta[name=robots]").getAttribute("content"),
    process.env.SITE_URL ? /^index/ : /^noindex/,
  );
  assert(
    (await (await fetch(url + "/sitemap.xml")).text()).includes(
      origin + "/privacy/",
    ),
  );
  if (process.env.PLAY_STORE_URL)
    assert.equal(
      await page.locator("a.store").first().getAttribute("href"),
      process.env.PLAY_STORE_URL,
    );
  assert.ok(
    JSON.parse(
      await page.locator('script[type="application/ld+json"]').textContent(),
    )["@graph"],
  );
  await page.addScriptTag({ path: "node_modules/axe-core/axe.min.js" });
  const issues = await page.evaluate(async () =>
    (await axe.run()).violations.map((v) => [
      v.id,
      v.nodes[0].target,
      v.nodes[0].failureSummary,
    ]),
  );
  console.log("Accessibility:", JSON.stringify(issues));
  for (const [name, width, height] of [
    ["desktop", 1440, 960],
    ["mobile", 390, 844],
    ["small", 320, 700],
    ["tablet", 900, 900],
  ]) {
    await page.setViewportSize({ width, height });
    await page.evaluate(async () => {
      await document.fonts.ready;
      await Promise.all(
        [...document.images].map((img) => {
          img.loading = "eager";
          return img.decode();
        }),
      );
    });
    assert(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    if (name === "desktop" || name === "mobile") {
      await page.screenshot({
        path: "reports/" + name + ".png",
        fullPage: true,
      });
      await sharp("reports/" + name + ".png")
        .resize(name === "desktop" ? 760 : 250)
        .png()
        .toFile("reports/" + name + "-small.png");
      await page.screenshot({ path: "reports/" + name + "-hero.png" });
    }
    if (name === "mobile") {
      await page.locator(".toggle").click();
      await page.locator('nav a[href="#levels"]').click();
      assert.equal(await page.locator("nav").isVisible(), false);
    }
  }
  await page.locator(".gallery button").first().click();
  await page.getByLabel("Next screenshot").click();
  assert.match(await page.locator("figcaption").textContent(), /Level 29/);
  await page.keyboard.press("ArrowLeft");
  await page.getByLabel("Close screenshot").click();
  await page.locator(".tabs button").nth(1).click();
  assert.match(await page.locator(".cutout img").getAttribute("alt"), /Star/);
  await page.locator(".tabs button").last().click();
  assert.match(
    await page.locator(".cutout img").getAttribute("alt"),
    /Phoenix/,
  );
  for (const q of await page.locator("summary").all()) {
    await q.click();
    await q.click();
  }
  const store = page.locator("button.store");
  if (await store.count())
    for (const b of await store.all()) {
      await b.click();
      await page.locator("dialog[open]").waitFor();
      await page.keyboard.press("Escape");
    }
  await page.locator(".hero .actions > .button").click();
  const arrow = (id) =>
    page.locator('g[aria-label^="Arrow ' + (id + 1) + ',"]');
  const hint = page.locator(".status button");
  for (let i = 0; i < 3; i++) await arrow(0).press("Enter");
  await page.getByText("Out of hearts").waitFor();
  async function checkReplay(state) {
    const button = page.getByRole("button", { name: /Play again/ });
    await page.mouse.move(0, 0);
    await page.locator(".board").screenshot({ path: "reports/" + state + ".png" });
    for (const hover of [false, true]) {
      if (hover) await button.hover();
      const colors = await button.evaluate((el) => {
        const css = getComputedStyle(el);
        return [css.color, css.backgroundColor];
      });
      assert.equal(colors[0], "rgb(255, 255, 255)");
      assert.equal(colors[1], hover ? "rgb(20, 62, 215)" : "rgb(34, 85, 238)");
    }
  }
  await checkReplay("lost");
  await page.getByText("Play again").click();
  let active = pieces;
  while (active.length) {
    await hint.click();
    const next = active.find((p) => free(p, active));
    assert.ok(next);
    assert.equal(await arrow(next.id).getAttribute("class"), "suggested");
    await arrow(next.id).press("Space");
    active = active.filter((p) => p !== next);
    await arrow(next.id).waitFor({ state: "detached" });
  }
  await page.getByText("Board cleared!").waitFor();
  await checkReplay("cleared");
  await page.locator(".hud button").click();
  await page.emulateMedia({ reducedMotion: "no-preference" });
  await page.goto(url, { waitUntil: "networkidle" });
  await arrow(1).press("Enter");
  await arrow(1).waitFor({ state: "detached" });
  await page.locator('footer a[href="/privacy/"]').click();
  await page.locator(".policy h1").waitFor();
  if (!(await page.evaluate(() => !!window.axe)))
    await page.addScriptTag({ path: "node_modules/axe-core/axe.min.js" });
  assert.deepEqual(
    await page.evaluate(async () =>
      (await axe.run()).violations.map((v) => v.id),
    ),
    [],
  );
  assert.deepEqual(errors, []);
  assert.deepEqual(issues, []);
  console.log(
    "PASS: static routes, responsive layouts, menu, gallery controls, FAQ, availability, keyboard play, retry, win, motion and privacy",
  );
} finally {
  await browser?.close();
  server.close();
}
