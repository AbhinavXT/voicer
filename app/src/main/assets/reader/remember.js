"use strict";

/*
 * Copies the sign-ins of remembered sites out of the private session, and puts them back into a new one.
 * The app holds the encrypted copy; nothing is stored here.
 *
 * Every message carries the app's `epoch`. It changes when a private session ends, so that the emptying of the
 * cookie jar which follows is never taken for the site's own doing.
 */
(() => {
  const STORE = "firefox-private";
  let port = null;
  let epoch = 0;
  let sites = new Set();
  let restoring = false;
  const changed = new Set();
  let timer = null;
  /** Scripts that put saved storage back, by origin. */
  const seeds = new Map();

  /** This script may start before the app listens, and is not told so: it calls until the app greets it. */
  function connect() {
    const p = browser.runtime.connectNative("remember");
    const again = setTimeout(() => { p.disconnect(); connect(); }, 1000);
    p.onMessage.addListener((message) => {
      clearTimeout(again);
      port = p;
      onMessage(message);
    });
  }

  const siteOf = (host) =>
    browser.publicSuffix.getDomain(host, { allowIPAddress: true, allowPlainSuffix: true, allowUnknownSuffix: true }) || host;

  const within = (host, site) => host === site || host.endsWith("." + site);

  /** The remembered site a cookie is for: the one it was set by, or the one it was set under. */
  function ownerOf(cookie) {
    const host = hostOf(cookie);
    for (const site of sites) if (within(host, site)) return site;
    return null;
  }

  function hostOf(cookie) {
    const top = cookie.partitionKey && cookie.partitionKey.topLevelSite;
    return top ? new URL(top).hostname : cookie.domain.replace(/^\./, "");
  }

  const allCookies = () => browser.cookies.getAll({ storeId: STORE, partitionKey: {}, firstPartyDomain: null });

  /**
   * Deletes a site's cookies from the private session, which the browser engine does not do for one site alone. The
   * answer names the site only if none is left.
   */
  async function signOut({ site, requestId }) {
    let left = true;
    try {
      for (const origin of [...seeds.keys()]) if (within(new URL(origin).hostname, site)) await dropSeed(origin);
      const mine = async () => (await allCookies()).filter((c) => within(hostOf(c), site));
      for (const c of await mine()) {
        const details = {
          url: `${c.secure ? "https" : "http"}://${c.domain.replace(/^\./, "")}${c.path}`,
          name: c.name, storeId: STORE, firstPartyDomain: c.firstPartyDomain || "",
        };
        if (c.partitionKey) details.partitionKey = c.partitionKey;
        await browser.cookies.remove(details);
      }
      left = (await mine()).length > 0;
    } catch (e) { /* Then it is not known to be done. */ }
    port.postMessage({ type: "site", requestId, site: left ? "" : site });
  }

  async function report(names) {
    const now = epoch;
    const all = await allCookies();
    if (now !== epoch || restoring) return;
    for (const site of names) {
      port.postMessage({ type: "cookies", epoch, site, cookies: all.filter((c) => ownerOf(c) === site) });
    }
  }

  browser.cookies.onChanged.addListener(({ cookie }) => {
    if (restoring || cookie.storeId !== STORE) return;
    const site = ownerOf(cookie);
    if (!site) return;
    changed.add(site);
    if (timer) return;
    timer = setTimeout(() => {
      timer = null;
      const names = [...changed];
      changed.clear();
      report(names);
    }, 500);
  });

  async function putCookie(c) {
    const host = c.domain.replace(/^\./, "");
    const details = {
      url: `${c.secure ? "https" : "http"}://${host}${c.path}`,
      name: c.name, value: c.value, path: c.path, secure: c.secure, httpOnly: c.httpOnly, sameSite: c.sameSite,
      storeId: STORE, firstPartyDomain: c.firstPartyDomain || "",
    };
    if (!c.hostOnly) details.domain = c.domain;
    if (c.partitionKey) details.partitionKey = c.partitionKey;
    // Those without a date would end with the session, which is what remembering is there to outlast.
    if (c.expirationDate) details.expirationDate = c.expirationDate;
    try { await browser.cookies.set(details); } catch (e) { /* One refused cookie must not cost the others. */ }
  }

  /** Runs in the page before its own scripts, which may look for their data at once. */
  function seed(origin, data) {
    if (location.origin !== origin) return;
    try {
      if (localStorage.length === 0) for (const key of Object.keys(data)) localStorage.setItem(key, data[key]);
    } catch (e) { /* The page has no storage. */ }
    browser.runtime.sendMessage({ seeded: origin });
  }

  async function dropSeed(origin) {
    const script = seeds.get(origin);
    seeds.delete(origin);
    if (script) await script.unregister();
  }

  async function putStorage(origin, data) {
    const url = new URL(origin);
    const script = await browser.contentScripts.register({
      matches: [`${url.protocol}//${url.hostname}/*`],
      js: [{ code: `(${seed})(${JSON.stringify(origin)}, ${JSON.stringify(data)});` }],
      runAt: "document_start",
    });
    seeds.set(origin, script);
  }

  browser.runtime.onMessage.addListener((message) => { if (message.seeded) dropSeed(message.seeded); });

  async function restore(message) {
    epoch = message.epoch;
    restoring = true;
    sites = new Set(message.sites.map((s) => s.name));
    for (const origin of [...seeds.keys()]) await dropSeed(origin);
    for (const site of message.sites) {
      await Promise.all(site.cookies.map(putCookie));
      for (const [origin, data] of Object.entries(site.storage)) {
        try { await putStorage(origin, data); } catch (e) { /* As above. */ }
      }
    }
    // The changes just made are still being announced.
    await new Promise((done) => setTimeout(done, 50));
    if (epoch !== message.epoch) return;
    restoring = false;
    port.postMessage({ type: "restored", epoch });
  }

  function onMessage(message) {
    switch (message.type) {
      case "restore": restore(message); break;
      case "site": {
        let site = message.host;
        try { site = siteOf(message.host); } catch (e) { /* An odd host stands for itself. */ }
        port.postMessage({ type: "site", requestId: message.requestId, site });
        break;
      }
      case "signOut": signOut(message); break;
      case "remember":
        sites.add(message.site);
        report([message.site]);
        break;
      case "forget":
        sites.delete(message.site);
        for (const origin of [...seeds.keys()]) if (within(new URL(origin).hostname, message.site)) dropSeed(origin);
        break;
    }
  }

  connect();
})();
