"use strict";

/*
 * Turns the page into an ordered list of text blocks, without touching the page.
 *
 * A block is a run of inline text between two block boundaries. Its whitespace is collapsed, and `parts`
 * records where each stretch came from, so any [start, end) of its text maps back to a DOM Range.
 */
const VoicerExtract = (() => {
  const NOT_TEXT = new Set([
    "SCRIPT", "STYLE", "NOSCRIPT", "TEMPLATE", "SVG", "CANVAS", "VIDEO", "AUDIO", "IFRAME", "OBJECT", "EMBED",
    "SELECT", "TEXTAREA", "INPUT", "PROGRESS", "METER", "RT", "RP",
  ]);
  const NOT_ARTICLE = new Set(["BUTTON", "NAV", "FOOTER", "ASIDE", "DIALOG"]);
  const SKIP_ROLES = new Set([
    "navigation", "menu", "menubar", "toolbar", "dialog", "alertdialog", "banner", "complementary", "contentinfo",
    "search", "tablist", "button", "tooltip",
  ]);
  // Whole class or id tokens that name page furniture. Ignored when the element holds most of the page's text.
  const FURNITURE = /^(comments?|comment-?(list|section|area|respond)|respond|disqus(_thread)?|sidebar|related(-posts?|-articles?)?|recommended|share|sharing|social(-share|-links)?|sharedaddy|cookie(-banner|-notice|-consent)?|consent|newsletter|advert(isement)?s?|ads?|promo|breadcrumbs?|pagination|toc|mw-editsection|reference|references|navbox|noprint)$/i;
  const HEADING = /^H[1-6]$/;
  const CJK = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/;

  function isFurniture(el, pageLength) {
    const tokens = [...el.classList];
    if (el.id) tokens.push(el.id);
    if (!tokens.some((t) => FURNITURE.test(t))) return false;
    return (el.textContent || "").length < pageLength / 2;
  }

  function skipped(el, style, pageLength, everything) {
    if (NOT_TEXT.has(el.tagName.toUpperCase()) || style.display === "none") return true;
    if (everything) return false;
    if (NOT_ARTICLE.has(el.tagName) || el.getAttribute("aria-hidden") === "true") return true;
    const role = el.getAttribute("role");
    if (role && SKIP_ROLES.has(role)) return true;
    // A HEADER belongs to the site unless it sits in the article, where it holds the title.
    if (el.tagName === "HEADER" && !el.closest("article, main, [role=main]")) return true;
    if (el === document.body || el === document.documentElement) return false;
    return isFurniture(el, pageLength);
  }

  function childrenOf(el) {
    if (el.tagName === "SLOT") {
      const assigned = el.assignedNodes({ flatten: true });
      if (assigned.length) return assigned;
    }
    const shadow = el.openOrClosedShadowRoot || el.shadowRoot;
    return (shadow || el).childNodes;
  }

  /** All text blocks under [root]; menus, footers, comments and the like only if [everything]. */
  function collect(root, everything = false) {
    const blocks = [];
    const pageLength = (document.body.textContent || "").length;
    let current = null;

    function flush() {
      if (current) {
        const trimmed = current.text.replace(/\s+$/, "");
        if (/[\p{L}\p{N}]/u.test(trimmed)) {
          current.text = trimmed;
          blocks.push(current);
        }
      }
      current = null;
    }

    function addText(node, owner, inLink) {
      const data = node.data;
      let i = 0;
      while (i < data.length) {
        const space = /\s/.test(data[i]);
        if (data[i] === "\u00ad" || data[i] === "\u200b") { i++; continue; }
        if (space) {
          let j = i + 1;
          while (j < data.length && /\s/.test(data[j])) j++;
          if (current && !current.text.endsWith(" ")) {
            current.parts.push({ at: current.text.length, node, offset: i });
            current.text += " ";
            if (inLink) current.linkLength++;
          }
          i = j;
          continue;
        }
        let j = i + 1;
        while (j < data.length && !/[\s\u00ad\u200b]/.test(data[j])) j++;
        if (!current) current = { text: "", parts: [], owner, node, linkLength: 0 };
        current.parts.push({ at: current.text.length, node, offset: i });
        current.text += data.slice(i, j);
        if (inLink) current.linkLength += j - i;
        i = j;
      }
    }

    function walk(node, owner, inLink, visible) {
      if (node.nodeType === Node.TEXT_NODE) {
        if (visible) addText(node, owner, inLink);
        return;
      }
      if (node.nodeType !== Node.ELEMENT_NODE) return;
      if (node.tagName === "BR") { flush(); return; }
      const style = getComputedStyle(node);
      if (skipped(node, style, pageLength, everything)) return;
      const inline = style.display.startsWith("inline") || style.display === "contents" || style.display.startsWith("ruby");
      if (!inline) flush();
      const nextOwner = inline ? owner : node;
      const shown = style.visibility === "visible";
      for (const child of childrenOf(node)) walk(child, nextOwner, inLink || node.tagName === "A", shown);
      if (!inline) flush();
    }

    walk(root, root, false, true);
    flush();
    return blocks;
  }

  function linkShare(block) {
    return block.linkLength / Math.max(1, block.text.length);
  }

  function isProse(block) {
    return block.text.length >= (CJK.test(block.text) ? 20 : 60) && linkShare(block) < 0.4;
  }

  function parentOf(el) {
    return el.assignedSlot || el.parentElement || (el.getRootNode() instanceof ShadowRoot ? el.getRootNode().host : null);
  }

  /** The deepest element that holds at least three quarters of the page's prose, or null if there is little. */
  function mainElement(blocks) {
    const weight = new Map();
    let total = 0;
    for (const block of blocks) {
      if (!isProse(block)) continue;
      total += block.text.length;
      for (let el = block.owner; el; el = parentOf(el)) weight.set(el, (weight.get(el) || 0) + block.text.length);
    }
    if (total < 200) return null;
    let best = null;
    // Ancestors are inserted after their first descendant, so the first hit is the deepest.
    for (const [el, w] of weight) {
      if (w < total * 0.75) continue;
      if (!best || isInside(el, best)) best = el;
    }
    return best;
  }

  function isInside(el, ancestor) {
    for (let e = el; e; e = parentOf(e)) if (e === ancestor) return true;
    return false;
  }

  /** The blocks worth reading aloud, in page order, and the element they came from. */
  function readable() {
    const all = collect(document.body);
    const root = mainElement(all);
    if (!root) return { root: document.body, blocks: all };
    const inside = all.filter((b) => isInside(b.owner, root));
    const kept = inside.filter((b) => linkShare(b) < 0.9 || HEADING.test(b.owner.tagName) || b.owner.tagName === "P");
    if (!kept.some((b) => b.owner.tagName === "H1")) {
      const title = all.slice(0, all.indexOf(inside[0])).filter((b) => b.owner.tagName === "H1").pop();
      if (title) kept.unshift(title);
    }
    return { root, blocks: kept };
  }

  /** Text nodes and offsets of character [index] of the block's text. */
  function locate(block, index) {
    let lo = 0;
    let hi = block.parts.length - 1;
    while (lo < hi) {
      const mid = (lo + hi + 1) >> 1;
      if (block.parts[mid].at <= index) lo = mid; else hi = mid - 1;
    }
    const part = block.parts[lo];
    return { node: part.node, offset: part.offset + index - part.at };
  }

  /** A Range over [start, end) of the block's text, or null if the page has changed under it. */
  function rangeOf(block, start, end) {
    if (end <= start || end > block.text.length) return null;
    const a = locate(block, start);
    const b = locate(block, end - 1);
    if (!a.node.isConnected || !b.node.isConnected) return null;
    try {
      const range = document.createRange();
      range.setStart(a.node, a.offset);
      range.setEnd(b.node, b.offset + 1);
      return range;
    } catch (e) {
      return null;
    }
  }

  /** Where the first part of the block at or after a DOM point is in the block's text, or -1 if it is all before. */
  function offsetAfter(block, node, offset) {
    const point = document.createRange();
    point.setStart(node, offset);
    for (const part of block.parts) {
      if (part.node === node) {
        const next = block.parts[block.parts.indexOf(part) + 1];
        const end = next ? next.at : block.text.length;
        if (part.offset + (end - part.at) > offset) return part.at + Math.max(0, offset - part.offset);
      } else if (part.node.isConnected && point.comparePoint(part.node, part.offset) > 0) {
        return part.at;
      }
    }
    return -1;
  }

  return { readable, collect, isInside, rangeOf, offsetAfter };
})();
