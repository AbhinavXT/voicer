"use strict";

/*
 * Turns the page into an ordered list of text blocks, without touching the page.
 *
 * A block is a run of inline text between two block boundaries. Its whitespace is collapsed, and `parts`
 * records where each stretch came from, so any [start, end) of its text maps back to a DOM Range.
 *
 * A picture's description is a block without parts, whose `node` is the picture.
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
  // Whole class or id tokens that name page furniture.
  const FURNITURE = /^(sidebar|related(-posts?|-articles?)?|recommended|share|sharing|social(-share|-links)?|sharedaddy|cookie(-banner|-notice|-consent)?|consent|newsletter|advert(isement)?s?|ads?|promo|breadcrumbs?|pagination|toc|mw-editsection|reference|references|navbox|noprint)$/i;
  const COMMENTS = /^(comments?|comment-?(list|section|area|respond)|respond|disqus(_thread)?)$/i;
  const HEADING = /^H[1-6]$/;
  /** How far above its main element an article's other parts are looked for: an advert may split it in two. */
  const NEAR = 5;
  /** Smaller pictures, in CSS pixels, are icons and smileys. */
  const PICTURE = 64;
  const FILE_NAME = /^\S+\.(jpe?g|png|gif|webp|svg|avif)$/i;
  /** Longer headings of table columns are sentences, and not names to be said before every cell. */
  const LONGEST_NAME = 60;
  const CJK = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/;

  /**
   * How much of the page's visible prose each element holds. What looks like furniture by its name may
   * hold the article: sites put role=dialog or aria-hidden around the page, or "share" on its wrapper.
   */
  function measure() {
    const held = new Map();
    let total = 0;
    for (const block of collect(document.body, null)) {
      const length = prose(block);
      total += length;
      for (let el = block.owner; el; el = parentOf(el)) held.set(el, (held.get(el) || 0) + length);
    }
    return { of: (el) => held.get(el) || 0, total };
  }

  function skipped(el, style, weights) {
    if (NOT_TEXT.has(el.tagName.toUpperCase()) || style.display === "none") return true;
    if (!weights || el === document.body || el === document.documentElement) return false;
    const names = el.id ? [...el.classList, el.id] : [...el.classList];
    // Comments may outweigh the article, so they are read only on a page with next to nothing else.
    if (names.some((n) => COMMENTS.test(n))) return weights.total - weights.of(el) > 500;
    // Text hidden from screen readers is a copy or an ornament, or else the whole page behind a notice.
    if (el.getAttribute("aria-hidden") === "true") return weights.of(el) <= weights.total * 0.2;
    const tagged = NOT_ARTICLE.has(el.tagName) ||
      // A HEADER belongs to the site unless it sits in the article, where it holds the title.
      (el.tagName === "HEADER" && !el.closest("article, main, [role=main]"));
    if (tagged) return weights.of(el) <= weights.total * 0.8;
    // Roles and names are given more loosely than tags, so holding half the text outweighs them.
    const named = SKIP_ROLES.has(el.getAttribute("role")) || names.some((n) => FURNITURE.test(n));
    return named && weights.of(el) <= weights.total * 0.5;
  }

  function childrenOf(el) {
    if (el.tagName === "SLOT") {
      const assigned = el.assignedNodes({ flatten: true });
      if (assigned.length) return assigned;
    }
    const shadow = el.openOrClosedShadowRoot || el.shadowRoot;
    return (shadow || el).childNodes;
  }

  /** What a picture shows, in the page's own words; "" if it does not say, or is only an ornament. */
  function description(img) {
    const text = (img.getAttribute("alt") || "").replace(/\s+/g, " ").trim();
    if (text.length < 3 || FILE_NAME.test(text) || !/[\p{L}\p{N}]/u.test(text)) return "";
    if (["presentation", "none"].includes(img.getAttribute("role"))) return "";
    const box = img.getBoundingClientRect();
    if (box.width < PICTURE || box.height < PICTURE || getComputedStyle(img).visibility !== "visible") return "";
    return text;
  }

  const plain = (el) => el.textContent.replace(/[\u00ad\u200b]/g, "").replace(/\s+/g, " ").trim();

  /** The heading of the column of each cell under a table's heading row. Tables that only arrange a page have none. */
  function columnsOf(table) {
    const names = new Map();
    if (["presentation", "none"].includes(table.getAttribute("role")) || table.querySelector("table")) return names;
    const rows = [...table.rows];
    const isHead = (row) => row.cells.length > 1 &&
      (row.parentElement.tagName === "THEAD" || [...row.cells].every((c) => c.tagName === "TH"));
    let heads = null;
    /** Columns taken by cells from rows above, and for how many more rows. */
    let taken = [];
    for (const row of rows) {
      const head = isHead(row);
      const now = [];
      let at = 0;
      for (const cell of row.cells) {
        while (taken[at] > 0) at++;
        for (let i = 0; i < Math.min(cell.colSpan, 100); i++) {
          if (head) now[at + i] = plain(cell);
          if (cell.rowSpan > 1) taken[at + i] = cell.rowSpan;
          if (i > 0 || head || !heads || cell.tagName === "TH") continue;
          const name = heads[at];
          if (name && name.length <= LONGEST_NAME && cell.colSpan === 1 && name !== plain(cell)) names.set(cell, name);
        }
        at += Math.max(1, cell.colSpan);
      }
      taken = Array.from(taken, (n) => Math.max(0, (n || 0) - 1));
      // Of several heading rows, the lowest is the most exact.
      if (head) heads = Object.assign(heads && !names.size ? heads : [], now);
    }
    return names;
  }

  /** All text blocks under [root]; menus, footers, comments and the like too if [weights] is null. With [images], what
   *  pictures show too. */
  function collect(root, weights = measure(), images = false) {
    const blocks = [];
    const tables = new Map();
    let cell = null;
    let code = false;
    let current = null;

    function flush() {
      if (current) {
        const trimmed = current.text.replace(/\s+$/, "");
        if (/[\p{L}\p{N}]/u.test(trimmed)) {
          current.text = trimmed;
          // The name is said once for a cell of several lines.
          if (current.cell && current.cell.first) {
            current.column = current.cell.column;
            current.cell.first = false;
          }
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
        if (!current) current = { text: "", parts: [], owner, node, linkLength: 0, cell, code };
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
      if (skipped(node, style, weights)) return;
      if (node.tagName === "IMG") {
        const text = images && visible ? description(node) : "";
        if (!text) return;
        flush();
        blocks.push({ text, parts: [], owner, node, linkLength: 0, cell: null, code: false, image: true });
        return;
      }
      const inline = style.display.startsWith("inline") || style.display === "contents" || style.display.startsWith("ruby");
      if (!inline) flush();
      const nextOwner = inline ? owner : node;
      const shown = style.visibility === "visible";
      const before = { cell, code };
      if (node.tagName === "TABLE") tables.set(node, columnsOf(node));
      if (node.tagName === "TD" || node.tagName === "TH") {
        const names = tables.get(node.closest("table"));
        // Without named columns, a table is as likely there to arrange the page.
        cell = names && names.size ? { column: names.get(node) || "", first: true } : null;
      }
      if (node.tagName === "PRE") code = true;
      for (const child of childrenOf(node)) walk(child, nextOwner, inLink || node.tagName === "A", shown);
      if (!inline) flush();
      ({ cell, code } = before);
    }

    walk(root, root, false, true);
    flush();
    return blocks;
  }

  function linkShare(block) {
    return block.linkLength / Math.max(1, block.text.length);
  }

  /**
   * What a block says about where the article is. Long paragraphs say most, but short ones must count too: in a
   * chapter told in dialogue there may be no others, and its blurb would pass for the article.
   */
  function prose(block) {
    if (block.image || linkShare(block) >= 0.4) return 0;
    const long = block.text.length >= (CJK.test(block.text) ? 20 : 60);
    return block.text.length * (long ? 1 : 0.3);
  }

  function parentOf(el) {
    return el.assignedSlot || el.parentElement || (el.getRootNode() instanceof ShadowRoot ? el.getRootNode().host : null);
  }

  /** The deepest element that holds at least three quarters of the page's prose, or null if there is little. */
  function mainElement(blocks) {
    const weight = new Map();
    let total = 0;
    for (const block of blocks) {
      const amount = prose(block);
      if (!amount) continue;
      total += amount;
      for (let el = block.owner; el; el = parentOf(el)) weight.set(el, (weight.get(el) || 0) + amount);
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

  /** The blocks in [root], and the long paragraphs near it that look like the ones in it. */
  function withParts(all, root) {
    let near = root;
    for (let i = 0; i < NEAR && parentOf(near) && near !== document.body; i++) near = parentOf(near);
    const look = (b) => `${b.owner.tagName}.${b.owner.className}`;
    const counts = new Map();
    for (const b of all) {
      if (prose(b) && isInside(b.owner, root)) counts.set(look(b), (counts.get(look(b)) || 0) + prose(b));
    }
    const usual = [...counts].reduce((a, b) => (b[1] > a[1] ? b : a))[0];
    return all.filter((b) => isInside(b.owner, root) ||
      (prose(b) >= 80 && linkShare(b) < 0.25 && look(b) === usual && isInside(b.owner, near)));
  }

  /** Without the descriptions that the text next to the picture, often its caption, repeats. */
  function undoubled(blocks) {
    const said = (b) => b && b.text.toLowerCase().replace(/[.\s]+$/, "");
    return blocks.filter((b, i) => !b.image || (said(b) !== said(blocks[i - 1]) && said(b) !== said(blocks[i + 1])));
  }

  /** The blocks worth reading aloud, in page order. [found]: is there an article, or just whatever the page has? */
  function readable(images = false) {
    const all = undoubled(collect(document.body, measure(), images));
    const root = mainElement(all);
    if (!root) return { found: false, blocks: all };
    const inside = withParts(all, root);
    // A table row without its linked names would be numbers of nobody knows what.
    const kept = inside.filter((b) =>
      linkShare(b) < 0.9 || b.cell || HEADING.test(b.owner.tagName) || b.owner.tagName === "P");
    if (!kept.some((b) => b.owner.tagName === "H1")) {
      const title = all.slice(0, all.indexOf(inside[0])).filter((b) => b.owner.tagName === "H1").pop();
      if (title) kept.unshift(title);
    }
    return { found: true, blocks: kept };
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
    if (block.image) {
      if (!block.node.isConnected) return null;
      const range = document.createRange();
      range.selectNode(block.node);
      return range;
    }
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
    if (block.image) {
      if (!block.node.isConnected) return -1;
      const at = document.createRange();
      at.selectNode(block.node);
      return at.compareBoundaryPoints(Range.START_TO_START, point) >= 0 ? 0 : -1;
    }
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

  const isHeading = (block) => HEADING.test(block.owner.tagName);

  /** What decides whether the app reads it. "link": it is nothing but links. */
  function kind(block) {
    if (block.image) return "image";
    if (block.code) return "code";
    return linkShare(block) >= 0.9 && !block.cell && !isHeading(block) ? "link" : "text";
  }

  return { readable, collect, rangeOf, offsetAfter, isHeading, kind };
})();
