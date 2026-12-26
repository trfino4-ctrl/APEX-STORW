# APEX PAK Unpacker (SM4)

This folder vendors the core engine from [PAK ULTRA MASTER PRO](https://github.com/Kunal-CodeLab/PAK_ULTRA_MASTER_PRO), which advertises Tencent SM4 PAK support. This is an upstream claim, not a guarantee that every game build or key variant is supported.

## Run through GitHub Actions

1. Upload exactly one `.pak` file into the repository's `input/` folder (GitHub web UI is fine).
2. A push to `input/*.pak` automatically starts **APEX PAK Unpack (SM4)**.
3. Open **Actions → APEX PAK Unpack (SM4)** and download the `unpacked-pak-...` artifact.

The workflow runs a non-interactive wrapper; it does not run the tool's interactive menu. The uploaded input PAK is not modified. Extracted files are stored only in the Actions artifact and runner workspace.

## Local command

```bash
python -m pip install -r tools/pak-ultra/requirements.txt
python tools/pak-ultra/run_unpack.py
```

Place exactly one source PAK under `input/` first.

Upstream source and MIT license are retained. The output must be checked for extraction errors; SM4 support does not imply compatibility with every PAK variant.
