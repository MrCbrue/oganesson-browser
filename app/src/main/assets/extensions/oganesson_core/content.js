"use strict";

// Oganesson Reader Mode DOM extractor & cosmetic ad cleanup
browser.runtime.onMessage.addListener((msg) => {
  if (!msg || msg.type !== "extract_reader") return undefined;

  try {
    const title =
      (document.querySelector("h1") && document.querySelector("h1").innerText.trim()) ||
      document.title ||
      "";
    const bylineEl = document.querySelector(
      '[rel="author"], .byline, .author, [itemprop="author"]'
    );
    const byline = bylineEl ? bylineEl.innerText.trim().slice(0, 120) : "";
    const siteMeta = document.querySelector('meta[property="og:site_name"]');
    const siteName = (siteMeta && siteMeta.content) || location.hostname || "";

    const container =
      document.querySelector("article") ||
      document.querySelector("main") ||
      document.querySelector('[role="main"]') ||
      document.body;

    const nodes = container.querySelectorAll("p, h2, h3, blockquote, li");
    const seen = new Set();
    const paragraphs = [];
    for (let i = 0; i < nodes.length; i++) {
      const el = nodes[i];
      if (el.closest("nav, header, footer, aside, form, script, style")) continue;
      const txt = (el.innerText || "").replace(/\s+/g, " ").trim();
      if (txt.length < 30 && el.tagName !== "H2" && el.tagName !== "H3") continue;
      if (seen.has(txt)) continue;
      seen.add(txt);
      const prefix =
        el.tagName === "H2" || el.tagName === "H3"
          ? "## "
          : el.tagName === "BLOCKQUOTE"
          ? "> "
          : "";
      paragraphs.push(prefix + txt);
      if (paragraphs.length >= 160) break;
    }

    return Promise.resolve({
      title,
      byline,
      siteName,
      paragraphs,
    });
  } catch (_) {
    return Promise.resolve({
      title: document.title || "",
      byline: "",
      siteName: "",
      paragraphs: [],
    });
  }
});
