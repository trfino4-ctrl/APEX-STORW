#!/usr/bin/env python3
"""Build a metadata-only PS4 catalog and optimized BMP cover art from SuperPSX category pages.

This script intentionally extracts only game titles, short descriptions and artwork.
It does not inspect or store download-page URLs or file-host links.
"""
import os
import re
import sys
import time
import urllib.request
import urllib.error
from urllib.parse import urljoin, urlparse, urlsplit, urlunsplit, quote
from bs4 import BeautifulSoup
import subprocess
from concurrent.futures import ThreadPoolExecutor

BASE = "https://www.superpsx.com"
MAX_PAGES = 120
HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/122.0 Safari/537.36",
    "Accept": "text/html,application/xhtml+xml,image/avif,image/webp,*/*",
    "Accept-Language": "en-US,en;q=0.8",
}
SEED_ART = {
    "gta5": "assets/game_gta.jpg",
    "rdr2": "assets/game_rdr2.jpg",
    "gowr": "assets/game_gow.jpg",
    "spiderman2": "assets/game_spiderman.jpg",
    "cyberpunk2077": "assets/game_cyberpunk.jpg",
    "gt7": "assets/game_gt7.jpg",
    "eldenring": "assets/game_eldenring.jpg",
    "hogwartslegacy": "assets/game_hogwarts.jpg",
    "tlou1": "assets/game_lastofus.jpg",
    "forzahorizon5": "assets/game_forza.jpg",
    "resident4": "assets/game_re4.jpg",
    "ghosttsushima": "assets/game_ghost.jpg",
}

def fetch(url, timeout=25):
    parsed = urlsplit(url)
    encoded_path = quote(parsed.path, safe="/%:@!def fetch(url, timeout=25):
    request = urllib.request.Request(url, headers=HEADERS)'()*+,;=-._~")
    encoded_query = quote(parsed.query, safe="=&?/:;+,%@-._~")
    url = urlunsplit((parsed.scheme, parsed.netloc, encoded_path, encoded_query, parsed.fragment))
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        if response.status != 200:
            raise RuntimeError(f"HTTP {response.status}: {url}")
        return response.read()

def slugify(value):
    value = value.lower()
    value = re.sub(r"[^a-z0-9]+", "-", value).strip("-")
    return value[:72] or "ps4-game"

def extract_image(img):
    if not img:
        return None
    for attr in ("data-lazy-src", "data-lazyload-src", "data-src", "data-original",
                 "data-original-src", "data-thumb", "src"):
        value = img.get(attr)
        if value and not value.startswith("data:"):
            return value
    srcset = (img.get("srcset") or img.get("data-srcset") or
              img.get("data-lazy-srcset") or img.get("data-lazyload-srcset"))
    if srcset:
        return srcset.split(",")[0].strip().split(" ")[0]
    return None

def extract_cover(article, page_url):
    image = extract_image(article.select_one("img, picture source"))
    if image:
        return urljoin(page_url, image)

    # Penci theme uses a lazy-loaded CSS background stored in data-bgset.
    for element in article.select("[data-bgset], [data-background], [data-background-image], [data-src], [data-lazy-src]"):
        for attr in ("data-bgset", "data-background", "data-background-image", "data-src", "data-lazy-src"):
            value = element.get(attr)
            if value:
                candidate = value.split(",")[0].strip().split(" ")[0].strip("'\"()")
                if candidate and not candidate.startswith("data:"):
                    return urljoin(page_url, candidate)

    # Other WordPress themes store the thumbnail as a CSS background image.
    for element in [article] + article.select("[style]"):
        style = element.get("style", "")
        if "url(" in style:
            candidate = style.split("url(", 1)[1].split(")", 1)[0].strip().strip("'\" ")
            if candidate:
                return urljoin(page_url, candidate)

    # A linked image may be provided through the anchor URL rather than an IMG tag.
    for anchor in article.select("a[href]"):
        href = urljoin(page_url, anchor.get("href", ""))
        if re.search("[.](jpe?g|png|webp)(?:[?#].*)?$", href, re.I):
            return href
    return None

def parse_page(html, page_url):
    soup = BeautifulSoup(html, "html.parser")
    results = []
    seen = set()
    articles = soup.select("article, .post-item, .item, .penci-post-item")
    for article in articles:
        heading = article.select_one("h2, h3, .post-title, .entry-title, .penci-post-title a")
        title_anchor = heading.find_parent("a", href=True) if heading else None
        if not title_anchor and heading and heading.name == "a" and heading.get("href"):
            title_anchor = heading
        link_el = title_anchor or article.select_one("a[href]")
        if not heading or not link_el:
            continue
        title = heading.get_text(" ", strip=True)
        link = urljoin(page_url, link_el.get("href", ""))
        if not title or not link.startswith(BASE):
            continue
        image = extract_cover(article, page_url)
        excerpt_el = article.select_one(".excerpt, .post-excerpt, p")
        excerpt = excerpt_el.get_text(" ", strip=True) if excerpt_el else ""
        key = link.split("#", 1)[0].rstrip("/")
        if key in seen:
            continue
        seen.add(key)
        results.append({"title": title, "link": key, "image": image, "excerpt": excerpt})
    next_link = soup.select_one(".next, a[rel='next'], .pagenavi-item.next a, a[class*='next']")
    return results, bool(next_link)

def discover_detail_cover(game):
    """Fallback to the game's public article metadata when its category card has no thumbnail."""
    try:
        html = fetch(game["link"], timeout=20)
        soup = BeautifulSoup(html, "html.parser")
        for selector in ("meta[property='og:image']", "meta[name='twitter:image']"):
            meta = soup.select_one(selector)
            if meta and meta.get("content"):
                return urljoin(game["link"], meta["content"])
        image = soup.select_one(".post-content img, .entry-content img, article img")
        value = extract_image(image)
        return urljoin(game["link"], value) if value else None
    except Exception as exc:
        print(f"Detail artwork lookup skipped for {game['title']}: {exc}", file=sys.stderr)
        return None

def download_cover(url, destination):
    if not url:
        return False
    parsed = urlparse(url)
    if parsed.scheme not in ("http", "https"):
        return False
    temp = destination + ".download"
    try:
        data = fetch(url, timeout=35)
        if not data or len(data) > 18 * 1024 * 1024:
            return False
        with open(temp, "wb") as stream:
            stream.write(data)
        os.makedirs(os.path.dirname(destination), exist_ok=True)
        subprocess.run(
            ["convert", temp, "-auto-orient", "-resize", "240x135^",
             "-gravity", "center", "-extent", "240x135", "BMP3:" + destination],
            check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            timeout=30
        )
        return os.path.getsize(destination) > 1000
    except Exception as exc:
        print(f"Cover skipped: {url} ({exc})", file=sys.stderr)
        return False
    finally:
        try:
            if os.path.exists(temp):
                os.remove(temp)
        except OSError:
            pass

def fallback_catalog():
    os.makedirs("assets/covers", exist_ok=True)
    for game_id, source in SEED_ART.items():
        if os.path.isfile(source):
            destination = f"assets/covers/{game_id}.bmp"
            subprocess.run(
                ["convert", source, "-resize", "240x135^", "-gravity", "center",
                 "-extent", "240x135", "BMP3:" + destination],
                check=True
            )
    print("Using the 12 built-in catalog entries because SuperPSX could not be reached.")

def main():
    categories = [
        "/category/ps4/",
    ]
    best_games = []
    pages_checked = 0

    # Compare both known PS4 category paths and keep the one with the largest
    # actual game listing. Continue paging until the category runs out of posts.
    for category in categories:
        category_games = []
        used_links = set()
        for page in range(1, MAX_PAGES + 1):
            page_url = BASE + category if page == 1 else BASE + category.rstrip("/") + f"/page/{page}/"
            try:
                html = fetch(page_url)
                page_games, _has_next = parse_page(html, page_url)
                pages_checked += 1
            except Exception as exc:
                print(f"Page {page} unavailable ({page_url}): {exc}", file=sys.stderr)
                break

            new_count = 0
            for game in page_games:
                if game["link"] not in used_links:
                    used_links.add(game["link"])
                    category_games.append(game)
                    new_count += 1
            if new_count:
                print(f"{category} page {page}: +{new_count} games (total {len(category_games)})")
            if not page_games or new_count == 0:
                break
            time.sleep(0.12)

        if len(category_games) > len(best_games):
            best_games = category_games

    if not best_games:
        fallback_catalog()
        return 0

    os.makedirs("catalog", exist_ok=True)
    cover_dir = "assets/covers"
    if os.path.isdir(cover_dir):
        for name in os.listdir(cover_dir):
            path = os.path.join(cover_dir, name)
            if os.path.isfile(path):
                os.remove(path)
    else:
        os.makedirs(cover_dir)

    prepared = []
    used_ids = set()
    for game in best_games:
        if not game.get("image"):
            game["image"] = discover_detail_cover(game)
        base_id = slugify(game["title"])
        game_id = base_id
        suffix = 2
        while game_id in used_ids:
            game_id = f"{base_id}-{suffix}"
            suffix += 1
        used_ids.add(game_id)

        title = re.sub(r"[\t\r\n]+", " ", game["title"]).strip()
        category = "PS4"
        description = re.sub(r"[\t\r\n]+", " ", game["excerpt"]).strip()
        if len(description) > 170:
            description = description[:167].rsplit(" ", 1)[0] + "..."
        prepared.append((game_id, title, category, description, game.get("image")))

    def download_record(record):
        game_id, title, category, description, image_url = record
        ok = download_cover(image_url, f"{cover_dir}/{game_id}.bmp")
        if not ok:
            return None, title
        clean = lambda v: v.replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()
        row = "\t".join((game_id, clean(title), category, clean(description)))
        return row, title

    rows = []
    downloaded = 0
    # Keep page order while downloading covers in parallel to reduce build time.
    with ThreadPoolExecutor(max_workers=8) as executor:
        for row, title in executor.map(download_record, prepared):
            if row:
                rows.append(row)
                downloaded += 1
            else:
                print(f"No usable cover for: {title}", file=sys.stderr)

    if not rows:
        print("SuperPSX pages were found, but no usable cover images were retrieved.", file=sys.stderr)
        fallback_catalog()
        return 0

    with open("catalog/games.tsv", "w", encoding="utf-8") as output:
        output.write("# id<TAB>title<TAB>category<TAB>short description\n")
        output.write("\n".join(rows) + "\n")

    print(f"Catalog ready: {len(rows)} games, {downloaded} cover images, {pages_checked} pages checked.")
    print("Download links were not collected or added.")
    return 0

if __name__ == "__main__":
    sys.exit(main())
