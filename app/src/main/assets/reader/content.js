"use strict";

/*
 * Talks to the app over one port. The app asks for the page's text and says what is being spoken;
 * this script answers, highlights and scrolls. Block ids are indexes into `blocks`.
 */
(() => {
  const docId = Array.from(crypto.getRandomValues(new Uint32Array(4)), (n) => n.toString(36)).join("");
  let port = null;
  let root = null;
  let blocks = [];
  let lastUserScroll = 0;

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
      case "highlight": highlight(message); break;
      case "clear": clear(); break;
    }
  }

  function reply(message) {
    if (port) port.postMessage(message);
  }

  async function detectLanguage() {
    const declared = document.documentElement.lang || "";
    try {
      const sample = blocks.map((b) => b.text).join(" ").slice(0, 2000);
      const found = await browser.i18n.detectLanguage(sample);
      const top = found.languages[0];
      if (found.isReliable && top && top.language !== "un") {
        // Keep the declared region ("en-GB") when the page's own label agrees on the language.
        return declared.toLowerCase().split("-")[0] === top.language.split("-")[0] ? declared : top.language;
      }
    } catch (e) { /* No detector: trust the page. */ }
    return declared;
  }

  async function extract({ requestId, from }) {
    let start = { block: 0, offset: 0 };
    try {
      // Read the selection first: nothing below may be allowed to disturb it.
      const selection = getSelection();
      const selected = from === "selection" && selection.rangeCount ? selection.getRangeAt(0).cloneRange() : null;
      const found = VoicerExtract.readable();
      root = found.root;
      blocks = found.blocks;
      if (selected) {
        let at = startAt(selected);
        if (!at) {
          // The selection is outside the article: read on from there through everything on the page.
          root = document.body;
          blocks = VoicerExtract.collect(document.body, true);
          at = startAt(selected);
        }
        start = at || start;
      } else if (from === "screen") {
        start = startOnScreen();
      }
    } catch (e) {
      root = null;
      blocks = [];
    }
    const lang = await detectLanguage();
    reply({
      type: "text", requestId, title: document.title, lang,
      blocks: blocks.map((b, id) => ({ id, text: b.text })),
      startBlock: start.block, startOffset: start.offset,
    });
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

  /** Blocks that have appeared after the last known one, such as an endless page loading on. */
  function more({ requestId }) {
    const added = [];
    try {
      const last = blocks[blocks.length - 1];
      if (root && root.isConnected && last && last.node.isConnected) {
        const known = new Set(blocks.flatMap((b) => b.parts.map((p) => p.node)));
        for (const block of VoicerExtract.collect(document.body)) {
          if (known.has(block.node) || !VoicerExtract.isInside(block.owner, root)) continue;
          if (!(last.node.compareDocumentPosition(block.node) & Node.DOCUMENT_POSITION_FOLLOWING)) continue;
          if (block.linkLength / block.text.length >= 0.9) continue;
          added.push({ id: blocks.length, text: block.text });
          blocks.push(block);
        }
      }
    } catch (e) { /* The page is in flux: there is simply nothing more. */ }
    reply({ type: "more", requestId, blocks: added });
  }

  function paint(name, range) {
    try {
      if (range) CSS.highlights.set(name, new Highlight(range)); else CSS.highlights.delete(name);
    } catch (e) { /* Highlighting is a nicety; speech goes on without it. */ }
  }

  function highlight({ block, start, end, wordStart, wordEnd, scroll }) {
    const b = blocks[block];
    if (!b) return;
    const sentence = VoicerExtract.rangeOf(b, start, end);
    paint("voicer-sentence", sentence);
    paint("voicer-word", wordEnd > wordStart ? VoicerExtract.rangeOf(b, wordStart, wordEnd) : null);
    if (scroll && sentence) follow(sentence);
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
