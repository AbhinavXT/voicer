"use strict";

/*
 * Finds where a page goes on: the next page of an article, or the next chapter of a story. Only a link that says so
 * plainly counts, as the app opens it by itself. A wrong one is worse than none.
 */
const VoicerNext = (() => {
  const PART = "page|part|chapter|chap|episode|section|scene|book|volume";
  /** The whole of a link's text, once arrows and the like are taken off. */
  const NEXT = new RegExp("^(?:" + [
    `(?:(?:go|continue|on) to )?(?:the )?next(?: (?:${PART}))?`,
    "siguiente(?: (?:página|capítulo|parte))?", "(?:página|capítulo) siguiente",
    "(?:page |chapitre |partie )?suivante?", "nächste[rs]?(?: (?:seite|kapitel|teil))?", "weiter(?:lesen)?",
    "(?:pagina |capitolo )?successiv[oa]", "próxim[oa](?: (?:página|capítulo|parte))?", "volgende(?: (?:pagina|hoofdstuk))?",
    "następn[ya](?: (?:strona|rozdział))?", "nästa(?: (?:sida|kapitel))?", "sonraki(?: (?:sayfa|bölüm))?",
    "следующая(?: (?:страница|глава))?", "наступна(?: (?:сторінка|глава))?", "далее", "вперед", "अगला(?: (?:पृष्ठ|अध्याय))?",
    "次(?:へ|の?ページ|の?話|の?章)?", "下一?[页頁章节節话話回篇]", "다음(?: ?(?:화|페이지|장))?",
  ].join("|") + ")$", "iu");
  /** "Next: Chapter 12", or the bare "Chapter 12" of a link that is marked as the next. */
  const NEXT_PART = new RegExp(`^next(?: (?:${PART}))?\\s*[:\\-–—]?\\s*(?:${PART})?\\.?\\s*\\d+`, "iu");
  const NUMBERED = new RegExp(`\\b(?:${PART})\\b.{0,3}\\d|^\\d+$`, "iu");
  const ELSEWHERE = "[role=dialog], .comments, #comments, .comment-list, #disqus_thread, .related, .recommended, .carousel, .slider, .slick-slider, .swiper, .gallery, .calendar, .datepicker, table[role=grid]";

  const words = (text) => (text || "").replace(/[«»‹›<>→⇒➡▶►⟩❯❱→\u200b|]/gu, " ").replace(/\s+/g, " ").trim();
  const plain = (address) => address.href.split("#")[0];

  /** The address, if it is another page of this very site. */
  function usable(link) {
    const raw = link.getAttribute("href");
    if (!raw || raw.startsWith("#") || link.hasAttribute("download")) return null;
    let url;
    try { url = new URL(raw, document.baseURI); } catch (e) { return null; }
    if (url.protocol !== "https:" && url.protocol !== location.protocol) return null;
    if (url.protocol !== "https:" && url.protocol !== "http:") return null;
    const host = (h) => h.replace(/^www\./, "");
    if (host(url.host) !== host(location.host) || plain(url) === location.href.split("#")[0]) return null;
    return url.href;
  }

  function shown(link) {
    return link.getClientRects().length > 0 && getComputedStyle(link).visibility === "visible";
  }

  function says(link) {
    const texts = [link.textContent, link.getAttribute("aria-label"), link.title, ...[...link.querySelectorAll("img[alt]")].map((i) => i.alt)];
    const all = texts.map(words).filter(Boolean);
    if (all.some((t) => NEXT.test(t) || NEXT_PART.test(t))) return 2;
    // Blogs mark whatever they published next like this, so it must look like the next part of something.
    return link.relList.contains("next") && all.some((t) => NUMBERED.test(t)) ? 1 : 0;
  }

  function find() {
    // Of the page's head: said of pages that belong together.
    for (const link of document.querySelectorAll("head link[rel~=next][href]")) {
      const url = usable(link);
      if (url) return url;
    }
    let best = null;
    let bestScore = 0;
    for (const link of document.querySelectorAll("a[href]")) {
      const said = says(link);
      if (!said) continue;
      const url = usable(link);
      if (!url || !shown(link) || link.closest(ELSEWHERE)) continue;
      const score = said + (link.relList.contains("next") ? 2 : 0);
      // Of equals the later one: it stands below the text.
      if (score >= bestScore) { best = url; bestScore = score; }
    }
    return best;
  }

  return { find };
})();
