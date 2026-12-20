#!/usr/bin/env python3
"""Read-only GitHub issue command bridge for a PS4 FTP server.

Run locally on Android/Termux. It polls one GitHub issue for commands and
supports only: !ps4 ping, !ps4 list /absolute/path
"""
import json
import os
import time
import urllib.request
import urllib.error
from ftplib import FTP, error_perm

OWNER = "trfino4-ctrl"
REPO = "APEX-STORW"
ISSUE = 1
EXPECTED_COMMAND_AUTHOR = "trfino4-ctrl"
PS4_HOST = os.environ.get("PS4_FTP_HOST", "192.168.1.186")
PS4_PORT = int(os.environ.get("PS4_FTP_PORT", "2121"))
PS4_USER = os.environ.get("PS4_FTP_USER", "anonymous")
PS4_PASS = os.environ.get("PS4_FTP_PASS", "")
GITHUB_TOKEN = os.environ["GITHUB_TOKEN"]
STATE_FILE = os.path.expanduser("~/.apex-ps4-bridge-last-comment")
API = f"https://api.github.com/repos/{OWNER}/{REPO}/issues/{ISSUE}/comments"

def api_request(url, method="GET", payload=None):
    data = None if payload is None else json.dumps(payload).encode()
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Authorization", f"Bearer {GITHUB_TOKEN}")
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    req.add_header("User-Agent", "APEX-PS4-FTP-Bridge")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(req, timeout=20) as response:
        return json.loads(response.read().decode())

def reply(text):
    api_request(API, "POST", {"body": text[:6000]})

def ftp_connect():
    ftp = FTP()
    ftp.connect(PS4_HOST, PS4_PORT, timeout=8)
    ftp.login(PS4_USER, PS4_PASS)
    ftp.set_pasv(True)
    return ftp

def execute(command):
    if command == "!ps4 ping":
        ftp = ftp_connect()
        try:
            welcome = ftp.getwelcome()
            return f"PS4 FTP yanıt verdi. {welcome[:300]}"
        finally:
            ftp.quit()
    if command.startswith("!ps4 list "):
        path = command[len("!ps4 list "):].strip()
        if not path.startswith("/") or len(path) > 240 or any(c in path for c in "\r\n"):
            return "Hata: Mutlak ve geçerli bir klasör yolu kullan."
        ftp = ftp_connect()
        try:
            ftp.cwd(path)
            rows = []
            try:
                ftp.retrlines("LIST", rows.append)
            except error_perm:
                rows = ftp.nlst()
            return f"PS4 FTP klasörü: {path}\n" + ("\n".join(rows[:80]) or "(boş)") + (f"\n… {len(rows)-80} satır daha" if len(rows) > 80 else "")
        finally:
            ftp.quit()
    return "Komut tanınmadı. Kullanılabilenler: !ps4 ping veya !ps4 list /data"

def load_last():
    try:
        with open(STATE_FILE, "r", encoding="utf-8") as f:
            return int(f.read().strip())
    except (OSError, ValueError):
        return 0

def save_last(value):
    with open(STATE_FILE, "w", encoding="utf-8") as f:
        f.write(str(value))

def main():
    last_id = load_last()
    print(f"APEX bridge aktif: {PS4_HOST}:{PS4_PORT}; GitHub issue #{ISSUE}")
    while True:
        try:
            comments = api_request(API + "?per_page=100")
            for item in comments:
                cid = item["id"]
                if cid <= last_id:
                    continue
                last_id = max(last_id, cid)
                save_last(last_id)
                body = item.get("body") or ""
                author = (item.get("user") or {}).get("login", "")
                if author != EXPECTED_COMMAND_AUTHOR or not body.startswith("!ps4 "):
                    continue
                try:
                    result = execute(body.strip().splitlines()[0])
                except Exception as exc:
                    result = f"PS4 bağlantı/işlem hatası: {type(exc).__name__}: {str(exc)[:300]}"
                reply(f"**APEX Android Bridge**\nKomut: `{body.strip().splitlines()[0]}`\n\n```text\n{result}\n```")
            time.sleep(10)
        except KeyboardInterrupt:
            print("Bridge durduruldu.")
            break
        except Exception as exc:
            print(f"Bağlantı hatası: {type(exc).__name__}: {exc}")
            time.sleep(15)

if __name__ == "__main__":
    main()
