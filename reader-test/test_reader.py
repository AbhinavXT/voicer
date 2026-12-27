"""Runs the bundled page-reader extension in desktop Firefox against sample pages.

    pip install selenium
    FIREFOX=/path/to/firefox GECKODRIVER=/path/to/geckodriver python3 reader-test/test_reader.py

Only the native port is replaced: the app's end of it is played by this script through DOM events.
"""
import functools
import http.server
import json
import os
import pathlib
import shutil
import tempfile
import threading
import time

from selenium import webdriver
from selenium.webdriver.firefox.options import Options
from selenium.webdriver.firefox.service import Service
from selenium.webdriver.support.ui import WebDriverWait

HERE = pathlib.Path(__file__).resolve().parent
SOURCE = HERE.parent / "app/src/main/assets/reader"

SHIM = """
function testPort() {
  const on = [];
  document.addEventListener("to-page", (e) => on.forEach((f) => f(JSON.parse(e.detail))));
  return {
    onMessage: { addListener: (f) => on.push(f) },
    onDisconnect: { addListener: () => {} },
    postMessage: (m) => { document.documentElement.dataset.reply = JSON.stringify(m); },
  };
}
"""


def extension():
    out = pathlib.Path(tempfile.mkdtemp()) / "reader"
    shutil.copytree(SOURCE, out)
    manifest = json.loads((out / "manifest.json").read_text())
    manifest["permissions"] = ["<all_urls>"]
    # The rest has no page to be tested through, and needs the app.
    manifest["permissions"] += ["webRequest", "webRequestBlocking"]
    manifest["background"]["scripts"] = ["block.js"]
    blocker = (out / "block.js").read_text()
    # The app never answers here, so blocking stays as it starts out: on.
    assert blocker.count("  connect();\n})();") == 1
    (out / "block.js").write_text(blocker.replace("  connect();\n})();", "})();"))
    (out / "hosts.txt").write_text("# test\nlocalhost\n")
    (out / "manifest.json").write_text(json.dumps(manifest))
    script = (out / "content.js").read_text()
    call = 'browser.runtime.connectNative("browser")'
    assert call in script
    (out / "content.js").write_text(SHIM + script.replace(call, "testPort()"))
    return str(out)


class Page:
    def __init__(self, driver, url):
        self.d = driver
        driver.get(url)
        self.wait(lambda m: m["type"] == "hello")

    def wait(self, ok):
        def check(d):
            raw = d.execute_script("return document.documentElement.dataset.reply")
            return raw and ok(json.loads(raw)) and json.loads(raw)
        return WebDriverWait(self.d, 10).until(check)

    def send(self, **message):
        self.d.execute_script(
            "document.dispatchEvent(new CustomEvent('to-page', {detail: arguments[0]}))", json.dumps(message))

    def ask(self, request, **message):
        self.send(requestId=request, **message)
        return self.wait(lambda m: m.get("requestId") == request)

    def painted(self):
        # As the page sees it: extensions cannot go through these sets in every Firefox.
        return self.d.execute_script("""
            const text = (name) => CSS.highlights.has(name) ? [...CSS.highlights.get(name)].join("|") : null;
            return Object.fromEntries(["voicer-sentence", "voicer-word"].map((name) => [name, text(name)]));""")


def main():
    class Quiet(http.server.SimpleHTTPRequestHandler):
        def log_message(self, *args):
            pass

    handler = functools.partial(Quiet, directory=str(HERE))
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    base = f"http://127.0.0.1:{server.server_port}"

    options = Options()
    options.add_argument("-headless")
    if os.environ.get("FIREFOX"):
        options.binary_location = os.environ["FIREFOX"]
    driver = webdriver.Firefox(options=options, service=Service(os.environ.get("GECKODRIVER")))
    try:
        driver.install_addon(extension(), temporary=True)
        article(driver, base)
        plain(driver, base)
        data(driver, base)
        chapter(driver, base)
        late(driver, base)
        place(driver, base)
        following(driver, base)
        blocking(driver, base)
    finally:
        driver.quit()
    print("reader: all checks passed")


def article(driver, base):
    page = Page(driver, base + "/page.html")
    before = driver.execute_script("return document.body.innerHTML")
    got = page.ask(1, type="extract", **{"from": "screen"})
    texts = [b["text"] for b in got["blocks"]]
    assert texts == [
        "The Long Walk",
        "It was a bright cold day in April, and the clocks were striking thirteen. Nobody on the street looked up at them.",
        "Second part",
        "The hall smelt of boiled cabbage and old rag mats, and at one end a coloured poster had been tacked.",
        "First line of a chapter that uses breaks instead of paragraphs for its text.",
        "Second line of the same chapter, which should be its own block of text.",
        "He said, “Good morning,” and walked on through the wind until the street ended by the river bank.",
        "A short item",
        "Far below the fold there is one more paragraph, long enough to count as proper prose for the reader.",
    ], texts
    assert (got["title"], got["lang"], got["startBlock"]) == ("The Long Walk", "en-GB", 0), got

    # Highlights span inline tags and collapsed whitespace.
    end = texts[1].index("Nobody") - 1
    page.send(type="highlight", block=1, start=0, end=end, wordStart=9, wordEnd=15, scroll=True)
    painted = page.painted()
    assert " ".join(painted["voicer-sentence"].split()) == texts[1][:end], painted
    assert painted["voicer-word"] == "bright", painted
    page.send(type="clear")
    assert page.painted() == {"voicer-sentence": None, "voicer-word": None}

    # Selection: start at the selected word.
    driver.execute_script(
        "const t = document.getElementById('p2').firstChild; getSelection().setBaseAndExtent(t, 15, t, 17)")
    got = page.ask(2, type="extract", **{"from": "selection"})
    assert got["blocks"][got["startBlock"]]["text"][got["startOffset"]:].startswith("of boiled"), got
    # A selection outside the article reads from there too.
    driver.execute_script(
        "getSelection().selectAllChildren(document.querySelector('.comments p'))")
    got = page.ask(3, type="extract", **{"from": "selection"})
    assert got["blocks"][got["startBlock"]]["text"].startswith("A reader comment"), got

    # Following the sentence scrolls it into view, and "screen" starts from there.
    page.ask(4, type="extract", **{"from": "top"})
    page.send(type="highlight", block=8, start=0, end=20, wordStart=0, wordEnd=0, scroll=True)
    time.sleep(1.5)
    top = driver.execute_script("return document.getElementById('far').getBoundingClientRect().top / innerHeight")
    assert 0 <= top < 0.9, top
    got = page.ask(5, type="extract", **{"from": "screen"})
    assert got["startBlock"] == 8, got["startBlock"]

    # Text that loads later is appended once.
    assert page.ask(6, type="more")["blocks"] == []
    driver.execute_script(
        "const p = document.createElement('p'); p.textContent = 'Loaded later.'; document.querySelector('.post').append(p)")
    assert page.ask(7, type="more")["blocks"] == [{"id": 9, "text": "Loaded later.", "heading": False}]
    assert page.ask(8, type="more")["blocks"] == []
    driver.execute_script("document.querySelector('.post').lastChild.remove()")
    page.send(type="clear")
    assert driver.execute_script("return document.body.innerHTML") == before, "the page was modified"


def plain(driver, base):
    page = Page(driver, base + "/menu.html")
    got = page.ask(1, type="extract", **{"from": "screen"})
    assert [b["text"] for b in got["blocks"]] == ["Soup of the day", "Bread", "From the shadow"], got


def data(driver, base):
    """Cells know their column, and the app is told what is code, a line of links or a picture."""
    page = Page(driver, base + "/data.html")
    got = page.ask(1, type="extract", **{"from": "top"})["blocks"]
    assert all(b.get("kind") != "image" for b in got), got
    cells = [(b["text"], b.get("column", "")) for b in got]
    at = cells.index(("Apple", ""))
    assert cells[at:at + 5] == [("Apple", ""), ("20", "Price"), ("Up", "Change"), ("again", ""), ("Pear", "Name")], cells
    assert ("30", "Price") in cells and ("Only for looks", "") in cells, cells
    kinds = {b["text"]: b.get("kind") for b in got}
    assert kinds["let price = 20;"] == "code" and kinds["More prices"] == "link" and kinds["Pear"] is None, kinds
    assert any("smile stays inside" in t for t in kinds), kinds

    got = page.ask(2, type="extract", images=True, **{"from": "top"})["blocks"]
    assert [b["text"] for b in got if b.get("kind") == "image"] == ["A frozen orchard"], got
    picture = next(b["id"] for b in got if b.get("kind") == "image")
    page.send(type="highlight", block=picture, start=0, end=8, wordStart=0, wordEnd=0, scroll=True)
    assert page.painted()["voicer-sentence"] == "", page.painted()
    assert page.ask(3, type="more")["blocks"] == []
    driver.execute_script("getSelection().selectAllChildren(document.querySelector('figcaption'))")
    got = page.ask(4, type="extract", images=True, **{"from": "selection"})
    assert got["blocks"][got["startBlock"]]["text"] == "By a reader", got


def chapter(driver, base):
    """Short lines count as much as the blurb above them, whatever the page calls the element around them."""
    page = Page(driver, base + "/chapter.html")
    got = page.ask(1, type="extract", **{"from": "top"})
    texts = [b["text"] for b in got["blocks"]]
    assert texts[0] == "Chapter 9" and len(texts) == 42 and texts[-1] == "“Line 40, she said.”", texts


def late(driver, base):
    """Text that comes after the page is waited for, and reading survives the page being drawn anew."""
    page = Page(driver, base + "/late.html")
    got = page.ask(1, type="extract", **{"from": "top"})
    texts = [b["text"] for b in got["blocks"]]
    assert len(texts) == 5 and texts[-1].startswith("Paragraph 3"), texts
    driver.execute_script("dispatchEvent(new Event('redraw'))")
    page.send(type="highlight", block=3, start=0, end=11, wordStart=0, wordEnd=0, scroll=False)
    assert page.painted()["voicer-sentence"] == "Paragraph 2", page.painted()
    got = page.ask(2, type="more")
    assert [(b["id"], b["text"][:11]) for b in got["blocks"]] == [(5, "Paragraph 4")], got


def place(driver, base):
    """A page says nothing of itself until asked, then goes to its place and tells of later ones."""
    url = base + "/chapter.html"
    page = Page(driver, url)
    driver.execute_script("localStorage.setItem('progress', '7'); scrollTo(0, 100)")
    time.sleep(0.5)
    assert page.wait(lambda m: True)["type"] == "hello"

    page = Page(driver, url)
    page.send(type="keepPlace", scroll=400)
    told = page.wait(lambda m: m["type"] == "place")
    assert told["url"] == url and told["storage"] == {"progress": "7"} and "scroll" not in told, told
    WebDriverWait(driver, 5).until(lambda d: d.execute_script("return scrollY") == 400)
    time.sleep(0.5)
    driver.execute_script("scrollTo(0, 500)")
    told = page.wait(lambda m: m["type"] == "place" and m.get("scroll"))
    assert told["scroll"] == 500 and "storage" not in told, told

    page.send(type="dropPlace")
    driver.execute_script("scrollTo(0, 100)")
    time.sleep(3.5)
    assert page.wait(lambda m: True)["scroll"] == 500


def following(driver, base):
    """Only a plain link to the next part, on the same site, is told to the app."""
    page = Page(driver, base + "/chapter.html")
    n = 0

    def next_with(html, head=""):
        nonlocal n
        n += 1
        driver.execute_script("""
            document.querySelectorAll('.t').forEach((e) => e.remove());
            for (const [to, html] of [[document.head, arguments[1]], [document.body, arguments[0]]]) {
              const t = document.createElement('template'); t.innerHTML = html;
              for (const e of [...t.content.children]) { e.classList.add('t'); to.append(e); }
            }""", html, head)
        got = page.ask(n, type="extract", **{"from": "top"})
        assert got["blocks"][0]["heading"] and not got["blocks"][1]["heading"], got["blocks"][:2]
        return got["next"].replace(base, "")

    for html in ("<a href='/2'>Next</a>", "<a href='/2'>Next Chapter »</a>", "<a href='/2'><span>Next</span> →</a>",
                 "<a href='/2' aria-label='Next page'>›</a>", "<a href='/2'>Next: Chapter 10</a>", "<a href='/2'>下一章</a>",
                 "<a href='/2'>Nächstes Kapitel</a>", "<a rel='next' href='/2'>Chapter 10: The Sea</a>",
                 "<a href='/2'>Next</a><a href='/1'>Previous</a>"):
        assert next_with(html) == "/2", html
    for html in ("<a href='/2'>Next steps for your garden</a>", "<a href='https://example.org/2'>Next</a>",
                 "<a href='#'>Next</a>", "<a href='javascript:go()'>Next</a>", "<a href='/chapter.html#x'>Next</a>",
                 "<a rel='next' href='/2'>Ten soups for winter</a>", "<a href='/2' style='display:none'>Next</a>",
                 "<div class='comments'><a href='/2'>Next</a></div>", "<a href='/2'>Continue reading</a>"):
        assert next_with(html) == "", html
    assert next_with("<a href='/3'>Next</a>", "<link rel='next' href='/2'>") == "/2"
    assert page.ask(99, type="language")["lang"].startswith("en")


def blocking(driver, base):
    """Requests to a listed host fail, and others do not."""
    Page(driver, base + "/chapter.html")
    get = """const done = arguments[1];
        fetch(arguments[0], { mode: 'no-cors' }).then(() => done('loaded'), () => done('blocked'))"""
    assert driver.execute_async_script(get, base + "/page.html") == "loaded"
    listed = base.replace("127.0.0.1", "localhost") + "/page.html"
    assert driver.execute_async_script(get, listed) == "blocked"
    assert driver.execute_async_script(get, listed.replace("localhost", "ads.localhost")) == "blocked"


main()
