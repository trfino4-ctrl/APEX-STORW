# Android → PS4 FTP Bridge (read-only starter)

This bridge runs on the Android phone in the same Wi-Fi network as the PS4.
GitHub stores the command channel; **the phone**, not GitHub Actions, makes
the local FTP connection to `192.168.1.186:2121`. No router port-forwarding
or public exposure of the PS4 FTP server is required.

## Supported commands

Post a new comment on [issue #1](https://github.com/trfino4-ctrl/APEX-STORW/issues/1):

- `!ps4 ping` — test the FTP connection.
- `!ps4 list /data` — list one directory (read-only).

Only comments from the configured GitHub account are executed. This starter
does not upload, delete, rename, install, or execute files on the PS4.

## Android setup (Termux)

1. Install Termux from its official F-Droid or GitHub distribution.
2. Run:

```sh
pkg update -y
pkg install python -y
```

3. Download `bridge.py` from this repository and run it locally.
4. Create a fine-grained GitHub token limited to this repository with **Issues: Read and write**. Keep it on your phone only; never commit it or paste it into chat.
5. In Termux, set the token and start the bridge:

```sh
export GITHUB_TOKEN='YOUR_TOKEN'
export PS4_FTP_HOST='192.168.1.186'
export PS4_FTP_PORT='2121'
python bridge.py
```

The bridge polls every 10 seconds. Keep Termux running and exempt it from
battery optimization if Android suspends it. Stop with Ctrl+C.

## Security notes

- Keep the PS4 FTP server LAN-only; do not port-forward port 2121.
- The GitHub token is a secret. If it is exposed, revoke it immediately.
- The command channel is a GitHub issue. Do not post passwords or private data.
- The initial bridge is deliberately read-only and supports only ping/list.
