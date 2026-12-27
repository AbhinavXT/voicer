"use strict";

/*
 * On a remembered site, tells the app what the page has stored and how far it has been read, and goes back to
 * that place. Does nothing until the app asks, which it never does for other sites.
 */
const VoicerPlace = (() => {
  let send = null;
  let timer = null;
  let storedBefore = null;
  /** Null until the reader has moved, so that opening a page does not overwrite the place saved for it. */
  let moved = false;
  let returning = false;

  function stored() {
    try {
      const data = {};
      for (let i = 0; i < localStorage.length; i++) {
        const key = localStorage.key(i);
        data[key] = localStorage.getItem(key);
      }
      return data;
    } catch (e) {
      return null;
    }
  }

  function report() {
    if (!send) return;
    const message = { type: "place", url: location.href, title: document.title };
    if (moved) message.scroll = Math.round(scrollY);
    const data = stored();
    const text = data && JSON.stringify(data);
    if (text && text !== storedBefore) {
      storedBefore = text;
      message.origin = location.origin;
      message.storage = data;
    }
    send(message);
  }

  /** Pages grow as they load, so the place may not be there yet. */
  async function goTo(y) {
    returning = true;
    for (let i = 0; i < 20 && returning; i++) {
      // The site, or the reader, has already gone somewhere.
      if (i === 0 && scrollY > 50) break;
      scrollTo({ top: y, behavior: "instant" });
      if (Math.abs(scrollY - y) < 5) break;
      await new Promise((done) => setTimeout(done, 300));
    }
    returning = false;
  }

  function start(post, scroll) {
    if (send) return;
    send = post;
    if (scroll > 0) goTo(scroll);
    report();
    timer = setInterval(report, 3000);
  }

  function stop() {
    send = null;
    storedBefore = null;
    clearInterval(timer);
  }

  for (const event of ["touchmove", "wheel", "keydown"]) {
    addEventListener(event, () => { returning = false; }, { passive: true, capture: true });
  }
  addEventListener("scroll", () => { if (!returning) moved = true; }, { passive: true });
  document.addEventListener("visibilitychange", () => { if (document.hidden) report(); });
  addEventListener("pagehide", report, { capture: true });

  return { start, stop };
})();
