"use strict";

/*
 * Stops requests to the hosts in hosts.txt, which serve advertisements or watch visitors. The list is part of the
 * app: nothing is fetched to keep it, and nobody is told what was stopped.
 */
(() => {
  let on = true;
  let allowed = new Set();
  let hosts = new Set();

  const loaded = fetch(browser.runtime.getURL("hosts.txt")).then((r) => r.text()).then((text) => {
    hosts = new Set(text.split("\n").filter((line) => line && !line.startsWith("#")));
  }).catch(() => {});

  /** Whether the list has the host, or a domain that it is part of. */
  function listed(host) {
    for (let at = 0; at >= 0; at = host.indexOf(".", at) + 1 || -1) {
      if (hosts.has(host.slice(at))) return true;
    }
    return false;
  }

  function hostOf(url) {
    try { return new URL(url).hostname; } catch (e) { return ""; }
  }

  function judge(details) {
    if (!on || !listed(hostOf(details.url))) return {};
    const frames = details.frameAncestors || [];
    const page = frames.length ? frames[frames.length - 1].url : details.documentUrl || details.originUrl || "";
    return { cancel: !allowed.has(hostOf(page)) };
  }

  browser.webRequest.onBeforeRequest.addListener(
    // The first page may be faster than the list.
    (details) => details.type === "main_frame" ? {} : hosts.size ? judge(details) : loaded.then(() => judge(details)),
    { urls: ["http://*/*", "https://*/*", "ws://*/*", "wss://*/*"] }, ["blocking"]);

  /** As in remember.js: it calls until the app answers, which it does at once by saying what is set. */
  function connect() {
    const port = browser.runtime.connectNative("block");
    const again = setTimeout(() => { port.disconnect(); connect(); }, 1000);
    port.onMessage.addListener((message) => {
      clearTimeout(again);
      on = message.on;
      allowed = new Set(message.allowed);
    });
  }
  connect();
})();
