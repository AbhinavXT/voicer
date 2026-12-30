"use strict";

/*
 * Talks to the app over one port. The app asks for the page's text and says what is being spoken;
 * this script answers, highlights and scrolls. Block ids are indexes into `blocks`.
 */
(() => {
  const docId = Array.from(crypto.getRandomValues(new Uint32Array(4)), (n) => n.toString(36)).join("");
  let port = null;
  let blocks = [];
  /** Reading started from a selection outside the article, so it goes through everything on the page. */
  let everything = false;
  /** Read what pictures show, too. */
  let images = false;
  let lastUserScroll = 0;
  let lastRedraw = 0;

  function connect() {
    const p = browser.runtime.connectNative("browser");
    port = p;
    p.onMessage.addListener(onMessage);
    p.onDisconnect.addListener(() => { if (port === p) port = null; });
    p.postMessage({ type: "hello", docId });
  }

  function onMessage(message) {
    switch (message.type) {
      case "extract": extract(message); break;
      case "more": more(message); break;
      case "language": detectLanguage().then((lang) => reply({ type: "language", requestId: message.requestId, lang })); break;
      case "stopped": stopped(message); break;
      case "highlight": highlight(message); break;
      case "clear": clear(); break;
      case "keepPlace": VoicerPlace.start(reply, message.scroll); break;
      case "dropPlace": VoicerPlace.stop(); break;
    }
  }

  /** What of this page was stopped, as block.js knows. */
  async function stopped({ requestId }) {
    let urls = [];
    try { urls = await browser.runtime.sendMessage({ stopped: true }) || []; } catch (e) { /* Nobody has kept count. */ }
    reply({ type: "stopped", requestId, urls });
  }

  function reply(message) {
    if (port) port.postMessage(message);
  }

  async function detectLanguage() {
    const declared = document.documentElement.lang || "";
    try {
      const text = blocks.length ? blocks : VoicerExtract.readable().blocks;
      const sample = text.map((b) => b.text).join(" ").slice(0, 2000);
      const found = await browser.i18n.detectLanguage(sample);
      const top = found.languages[0];
      if (found.isReliable && top && top.language !== "un") {
        // Keep the declared region ("en-GB") when the page's own label agrees on the language.
        return declared.toLowerCase().split("-")[0] === top.language.split("-")[0] ? declared : top.language;
      }
    } catch (e) { /* No detector: trust the page. */ }
    return declared;
  }

  const sleep = (ms) => new Promise((done) => setTimeout(done, ms));

  /** The page's text. Pages often show their frame first and fetch the article after it, so little text is waited on. */
  async function readableSoon() {
    let result = VoicerExtract.readable(images);
    for (let i = 0; i < 6 && !result.found; i++) {
      await sleep(400);
      result = VoicerExtract.readable(images);
    }
    return result.blocks;
  }

  async function extract({ requestId, from, images: wanted }) {
    images = wanted === true;
    let start = { block: 0, offset: 0 };
    try {
      // Read the selection first: nothing below may be allowed to disturb it.
      const selection = getSelection();
      const selected = from === "selection" && selection.rangeCount ? selection.getRangeAt(0).cloneRange() : null;
      everything = false;
      blocks = selected ? VoicerExtract.readable(images).blocks : await readableSoon();
      if (selected) {
        let at = startAt(selected);
        if (!at) {
          // The selection is outside the article: read on from there through everything on the page.
          everything = true;
          blocks = VoicerExtract.collect(document.body, null, images);
          at = startAt(selected);
        }
        start = at || start;
      } else if (from === "screen") {
        start = startOnScreen();
      }
    } catch (e) {
      blocks = [];
    }
    const lang = await detectLanguage();
    reply({
      type: "text", requestId, title: document.title, lang,
      blocks: blocks.map(described),
      next: next(),
      startBlock: start.block, startOffset: start.offset,
    });
  }

  function described(block, id) {
    const all = { id, text: block.text, heading: VoicerExtract.isHeading(block) };
    const kind = VoicerExtract.kind(block);
    if (kind !== "text") all.kind = kind;
    if (block.column) all.column = block.column;
    return all;
  }

  function next() {
    try {
      return VoicerNext.find() || "";
    } catch (e) {
      return "";
    }
  }

  /** The start of a selection, but only if it falls in or before a block that follows it closely. */
  function startAt(range) {
    for (let i = 0; i < blocks.length; i++) {
      const offset = VoicerExtract.offsetAfter(blocks[i], range.startContainer, range.startOffset);
      if (offset < 0) continue;
      const first = VoicerExtract.rangeOf(blocks[i], offset, offset + 1);
      if (!first || !range.isPointInRange(first.startContainer, first.startOffset)) return null;
      return { block: i, offset };
    }
    return null;
  }

  function startOnScreen() {
    for (let i = 0; i < blocks.length; i++) {
      const range = VoicerExtract.rangeOf(blocks[i], 0, blocks[i].text.length);
      const rect = range && range.getBoundingClientRect();
      // Ignore a last line peeking out at the top edge.
      if (rect && rect.height > 0 && rect.bottom > 24) return { block: i, offset: 0 };
    }
    return { block: 0, offset: 0 };
  }

  /**
   * The blocks that now follow the last known one: an endless page has loaded on, or the article came after its
   * summary. The page may have been drawn anew meanwhile, so known text is recognised by its words too.
   */
  function added() {
    const now = everything ? VoicerExtract.collect(document.body, null, images) : VoicerExtract.readable(images).blocks;
    const nodes = new Set(blocks.flatMap((b) => [b.node, ...b.parts.map((p) => p.node)]));
    const texts = new Set(blocks.map((b) => b.text));
    const known = (b) => nodes.has(b.node) || texts.has(b.text);
    let last = now.length - 1;
    while (last >= 0 && !known(now[last])) last--;
    // Nothing known is left: this is another page.
    return last < 0 ? [] : now.slice(last + 1);
  }

  async function more({ requestId }) {
    let fresh = [];
    try {
      // Many pages load on only when their end comes into view, and take a moment.
      for (let i = 0; i < 4 && !fresh.length; i++) {
        if (i > 0) await sleep(500);
        fresh = added();
      }
    } catch (e) { /* The page is in flux: there is simply nothing more. */ }
    const answer = fresh.map((block, i) => described(block, blocks.length + i));
    blocks.push(...fresh);
    reply({ type: "more", requestId, blocks: answer, next: next() });
  }

  function paint(name, range) {
    try {
      if (range) CSS.highlights.set(name, new Highlight(range)); else CSS.highlights.delete(name);
    } catch (e) { /* Highlighting is a nicety; speech goes on without it. */ }
  }

  function highlight({ block, start, end, wordStart, wordEnd, scroll }) {
    let b = blocks[block];
    if (!b) return;
    if (!b.node.isConnected) b = redrawn(block) || b;
    const sentence = VoicerExtract.rangeOf(b, start, end);
    paint("voicer-sentence", sentence);
    paint("voicer-word", wordEnd > wordStart ? VoicerExtract.rangeOf(b, wordStart, wordEnd) : null);
    if (scroll && sentence) follow(sentence);
  }

  /** The block as it stands in the page now, if the page has replaced the elements it came from. */
  function redrawn(index) {
    if (Date.now() - lastRedraw < 1000) return null;
    lastRedraw = Date.now();
    const now = VoicerExtract.collect(document.body, null, images);
    let from = 0;
    for (let i = 0; i < blocks.length; i++) {
      if (blocks[i].node.isConnected) continue;
      const at = now.findIndex((b, j) => j >= from && b.text === blocks[i].text);
      if (at < 0) continue;
      blocks[i] = now[at];
      from = at + 1;
    }
    return blocks[index];
  }

  /** Keeps the sentence on screen, unless the reader has just scrolled somewhere else. */
  function follow(range) {
    if (Date.now() - lastUserScroll < 5000) return;
    const rect = range.getBoundingClientRect();
    if (rect.height === 0) return;
    const height = window.innerHeight;
    if (rect.top >= height * 0.08 && rect.bottom <= height * 0.85) return;
    const scroller = document.scrollingElement;
    if (scroller && scroller.scrollHeight > height + 1) {
      window.scrollBy({ top: rect.top - height * 0.25, behavior: "smooth" });
    } else {
      const parent = range.startContainer.parentElement;
      if (parent) parent.scrollIntoView({ block: "center", behavior: "smooth" });
    }
  }

  function clear() {
    paint("voicer-sentence", null);
    paint("voicer-word", null);
  }

  for (const event of ["touchmove", "wheel"]) {
    addEventListener(event, () => { lastUserScroll = Date.now(); }, { passive: true, capture: true });
  }
  // A page restored by Back keeps this script's state but has lost its port.
  addEventListener("pageshow", (e) => { if (e.persisted) connect(); });
  addEventListener("pagehide", () => { port = null; });

  connect();
})();
