import html
import json
import os
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

API_KEY ="AIzaSyD_nnmbaQ3c2fWI27nYWsTfGbmvvdnV-e0"
CACHE = {}  # repeat searches don't use quota

INDEX = Path(__file__).with_name("index.html")

# Stands in for the missing Android code: gives index.html an AndroidBridge
BRIDGE = r"""<script>
(() => {
  if (window.AndroidBridge) return;
  let queue = [], index = 0, state = "stopped", paused = false, error = "";
  let shuffle = false, repeat = false, yt = null, ytReady = false, mode = null;
  const audio = new Audio();  // for files imported from the device
  const box = document.createElement("div");
  box.style.cssText = "display:none;height:220px;margin:26px 0;border-radius:16px;overflow:hidden";
  box.innerHTML = '<div id="ytPlayer"></div>';
  const disc = document.getElementById("disc");
  disc.after(box);

  function show(video) {
    box.style.display = video ? "block" : "none";
    disc.style.display = video ? "none" : "";
  }
  function fail(text) { state = "error"; error = text; }
  function play(i) {
    if (!queue[i]) return;
    index = i; paused = false; error = ""; state = "loading";
    const t = queue[i];
    audio.pause();
    if (ytReady) yt.stopVideo();
    if (t.id && !t.uri) {
      mode = "yt"; show(true);
      if (ytReady) yt.loadVideoById(t.id);
    } else if (t.uri) {
      mode = "file"; show(false);
      audio.src = t.uri;
      audio.play().catch(() => fail("Tap play"));
    } else { mode = null; show(false); fail("Search this song to play it"); }
  }
  function next(step) {
    if (!queue.length) return;
    let i = (index + step + queue.length) % queue.length;
    if (shuffle && queue.length > 1)
      do { i = Math.floor(Math.random() * queue.length); } while (i === index);
    play(i);
  }
  function ended() { repeat ? play(index) : next(1); }

  audio.onplaying = () => { state = "playing"; paused = false; };
  audio.onpause = () => { if (mode === "file") paused = true; };
  audio.onended = ended;
  audio.onerror = () => { if (mode === "file") fail("Cannot play this file"); };

  window.onYouTubeIframeAPIReady = () => {
    yt = new YT.Player("ytPlayer", {
      width: "100%", height: "220", playerVars: {playsinline: 1},
      events: {
        onReady: () => { ytReady = true; if (mode === "yt") yt.loadVideoById(queue[index].id); },
        onStateChange: e => {
          if (mode !== "yt") return;
          if (e.data === 1) { state = "playing"; paused = false; }
          if (e.data === 2) { state = "playing"; paused = true; }
          if (e.data === 0) ended();
        },
        onError: () => fail("This video cannot be played here")
      }
    });
  };
  const tag = document.createElement("script");
  tag.src = "https://www.youtube.com/iframe_api";
  document.head.append(tag);

  window.AndroidBridge = {
    status() {
      let position = 0, duration = 0;
      if (mode === "yt" && ytReady) { position = yt.getCurrentTime() || 0; duration = yt.getDuration() || 0; }
      if (mode === "file") { position = audio.currentTime || 0; duration = audio.duration || 0; }
      return JSON.stringify({track: queue[index] || null, queue, index, state, paused,
                             error, shuffle, repeat, position, duration});
    },
    setQueue(json, i) {
      queue = JSON.parse(json);
      if (queue.length) return play(i);
      audio.pause(); if (ytReady) yt.stopVideo();
      mode = null; state = "stopped"; show(false);
    },
    control(action, value) {
      if (action === "next") next(1);
      else if (action === "prev") next(-1);
      else if (action === "shuffle") shuffle = !shuffle;
      else if (action === "repeat") repeat = !repeat;
      else if (action === "seek") {
        if (mode === "yt" && ytReady) yt.seekTo(Number(value), true);
        if (mode === "file") audio.currentTime = Number(value);
      } else if (action === "toggle") {
        const start = paused || state !== "playing";
        if (mode === "yt" && ytReady) start ? yt.playVideo() : yt.pauseVideo();
        if (mode === "file") start ? audio.play() : audio.pause();
      }
    },
    async search(q) {
      const done = window.__searchRes;
      try {
        const data = await (await fetch("/search?q=" + encodeURIComponent(q))).json();
        if (data.error) alert(data.error);
        done((data.songs || []).map(s => ({id: s.id, title: s.title, artist: s.channel, thumb: s.thumbnail})));
      } catch (e) { alert("Search failed. Is app.py running?"); done([]); }
    },
    pickFile() { document.getElementById("fileInput").click(); }
  };
})();
</script>
"""


def search_youtube(query):
    if query in CACHE:
        return CACHE[query]
    params = urllib.parse.urlencode({
        "part": "snippet",
        "q": query,
        "type": "video",
        "videoCategoryId": "10",  # Music
        "videoEmbeddable": "true",
        "maxResults": 15,
        "key": API_KEY,
    })
    url = "https://www.googleapis.com/youtube/v3/search?" + params
    with urllib.request.urlopen(url, timeout=10) as r:
        items = json.load(r).get("items", [])
    songs = [{
        "id": i["id"]["videoId"],
        "title": html.unescape(i["snippet"]["title"]),
        "channel": html.unescape(i["snippet"]["channelTitle"]),
        "thumbnail": i["snippet"]["thumbnails"]["default"]["url"],
    } for i in items]
    CACHE[query] = songs
    return songs


class Handler(BaseHTTPRequestHandler):
    def send(self, status, body, content_type):
        data = body.encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", content_type + "; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def send_json(self, status, obj):
        self.send(status, json.dumps(obj), "application/json")

    def do_GET(self):
        url = urllib.parse.urlparse(self.path)
        if url.path == "/":
            page = INDEX.read_text(encoding="utf-8")
            page = page.replace("<script>", BRIDGE + "<script>", 1)
            return self.send(200, page, "text/html")
        if url.path != "/search":
            return self.send_json(404, {"error": "Not found"})
        query = urllib.parse.parse_qs(url.query).get("q", [""])[0].strip()
        if not query:
            return self.send_json(400, {"error": "Type a song name"})
        try:
            self.send_json(200, {"songs": search_youtube(query)})
        except urllib.error.HTTPError as e:
            try:
                reason = json.load(e)["error"]["message"]
            except Exception:
                reason = "HTTP %s" % e.code
            self.send_json(502, {"error": "YouTube error: " + reason})
        except urllib.error.URLError:
            self.send_json(502, {"error": "No internet connection"})


if __name__ == "__main__":
    if not API_KEY:
        raise SystemExit("Set YOUTUBE_API_KEY first (see top of this file).")
    if not INDEX.exists():
        raise SystemExit("Put index.html in the same folder as app.py")
    print("Open http://localhost:8000")
    ThreadingHTTPServer(("127.0.0.1", 8000), Handler).serve_forever()
