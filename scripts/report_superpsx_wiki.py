#!/usr/bin/env python3
"""Index Viki/source-page buttons for SuperPSX entries without collecting file-host download URLs."""
import csv
import re
import sys
import time
import urllib.request
from urllib.parse import urljoin, urlsplit
from bs4 import BeautifulSoup

BASE = "https://www.superpsx.com"
CATEGORY = BASE + "/category/ps4/"
MAX_PAGES = 120
HEADERS = {
    "User-Agent": "Mozilla/5.0 (compatible; APEXStoreCatalogBot/1.0)",
    "Accept": "text/html,application/xhtml+xml",
}

def fetch(url):
    parsed = urlsplit(url)
    if parsed.scheme != "https" or parsed.hostname != "www.superpsx.com":
        raise ValueError("Only SuperPSX pages are fetched by this indexer")
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=25) as response:
        if response.status != 200:
            raise RuntimeError("HTTP " + str(response.status))
        return response.read()

def clean(value):
    return re.sub(r"[\\t\\r\\n]+", " ", str(value or "")).strip()

def main():
    seen = set()
    rows = []
    for page in range(1, MAX_PAGES + 1):
        page_url = CATEGORY if page == 1 else CATEGORY.rstrip("/") + f"/page/{page}/"
        try:
            soup = BeautifulSoup(fetch(page_url), "html.parser")
        except Exception as exc:
            print(f"Category page {page} stopped: {exc}", file=sys.stderr)
            break
        articles = soup.select("article, .post-item, .item, .penci-post-item")
        page_links = []
        for article in articles:
            heading = article.select_one("h2, h3, .post-title, .entry-title, .penci-post-title a")
            anchor = heading.find_parent("a", href=True) if heading else None
            if not anchor and heading and heading.name == "a" and heading.get("href"):
                anchor = heading
            if not anchor:
                anchor = article.select_one("a[href]")
            if not heading or not anchor:
                continue
            detail_url = urljoin(page_url, anchor.get("href", ""))
            if urlsplit(detail_url).hostname != "www.superpsx.com" or detail_url in seen:
                continue
            seen.add(detail_url)
            page_links.append((clean(heading.get_text(" ", strip=True)), detail_url))
        if not page_links:
            break

        for title, detail_url in page_links:
            try:
                detail = BeautifulSoup(fetch(detail_url), "html.parser")
                wiki = []
                for a in detail.select("a[href]"):
                    label = clean(a.get_text(" ", strip=True))
                    href = urljoin(detail_url, a.get("href", ""))
                    target = (label + " " + href).lower()
                    if re.search(r"\\bviki\\b", target):
                        if href not in wiki:
                            wiki.append(href)
                # Record only the Wiki destination and presence flag; never extract or save
                # downstream file-host URLs or resolve Download buttons.
                rows.append((title, detail_url, wiki[0] if wiki else "", "FOUND" if wiki else "NOT_FOUND", len(wiki)))
            except Exception as exc:
                rows.append((title, detail_url, "", "PAGE_ERROR", 0))
                print(f"Detail scan skipped for {title}: {exc}", file=sys.stderr)
            time.sleep(0.08)
        print(f"Page {page}: indexed {len(page_links)} game detail pages")
        time.sleep(0.12)

    with open("catalog/superpsx-wiki-index.tsv", "w", encoding="utf-8", newline="") as output:
        writer = csv.writer(output, delimiter="\\t", lineterminator="\\n")
        writer.writerow(["title", "superpsx_detail_page", "viki_destination", "viki_status", "viki_button_count"])
        writer.writerows(rows)
    print(f"Viki index complete: {len(rows)} game pages; {sum(1 for row in rows if row[3] == 'FOUND')} Viki buttons found.")

if __name__ == "__main__":
    main()
