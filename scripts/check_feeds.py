#!/usr/bin/env python3
"""Probe publisher-provided feeds without crawling articles. A source outage is diagnostic."""
import concurrent.futures
import json
import pathlib
import re
import time
import urllib.request
import xml.etree.ElementTree as ET

SOURCE = pathlib.Path("app/src/main/java/pt/dudu/futebol/News.java").read_text()
feeds = re.findall(r'\{"([^"]+)",\s*"(https://[^"]+)"\}', SOURCE)
if len(feeds) != 13:
    raise RuntimeError("Expected thirteen configured news sources")

def probe(source):
    name, url = source
    start = time.monotonic()
    result = {"source": name, "url": url}
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "FutebolDudu/0.1 (RSS diagnostics)"})
        with urllib.request.urlopen(req, timeout=8) as res:
            raw = res.read(4 * 1024 * 1024 + 1)
            if len(raw) > 4 * 1024 * 1024:
                raise ValueError("feed exceeds size limit")
            result.update(status=res.status, final_url=res.geturl(), bytes=len(raw),
                          content_type=res.headers.get("Content-Type"), etag=bool(res.headers.get("ETag")),
                          last_modified=bool(res.headers.get("Last-Modified")))
        root = ET.fromstring(raw)
        local = lambda tag: tag.rsplit("}", 1)[-1].lower()
        if local(root.tag) not in ("rss", "feed", "rdf"):
            raise ValueError("not RSS/Atom/RDF")
        items = [x for x in root.iter() if local(x.tag) in ("item", "entry")]
        result.update(items=len(items), has_date=sum(any(local(c.tag) in ("pubdate", "published", "updated", "date") for c in x) for x in items),
                      result="ok" if items else "empty")
    except Exception as exc:
        result.update(result="unverified", error=str(exc))
    result["seconds"] = round(time.monotonic() - start, 2)
    return result

candidates = [("PortuGOAL candidate", "https://portugoal.net/rss?format=feed&type=rss"), ("PortuGOAL home candidate", "https://portugoal.net/?format=feed&type=rss")]
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
    print(json.dumps({"configured": list(pool.map(probe, feeds)), "candidates": list(pool.map(probe, candidates))}, ensure_ascii=False, indent=2))
