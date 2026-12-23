# APEX FILES

APEX FILES is a public shared-file page. Anyone with the page URL can upload and download files. The original black/purple interface is retained.

## Deployment targets

- **Cloudflare Workers + R2**: serverless application and object storage. The Worker uses R2 multipart uploads for large files.
- **Node.js/Docker**: the original self-hosted Express server remains available under `server.js`.

## Cloudflare configuration

1. Create an R2 Standard bucket named `apex-files-data` in the Cloudflare dashboard.
2. Keep the Cloudflare account on the Workers Free plan. R2 has a monthly included allowance, but it is a metered service: usage above the included storage/operation allowances is billable.
3. In the GitHub repository, add Actions secrets:
   - `CLOUDFLARE_API_TOKEN`: a scoped API token with permission to deploy Workers and manage/deploy the configured R2 binding.
   - `CLOUDFLARE_ACCOUNT_ID`: the Cloudflare account ID.
4. Run **APEX FILES Cloudflare Deploy** from GitHub Actions → Actions → workflow.
5. The deployment log will show the `workers.dev` URL.

The deployment workflow is manual by design; it does not try to deploy until the account secrets have been added.

## Free-usage safeguards in this build

The Worker refuses new uploads when the stored objects reach 8 GiB or 1,000 files, and it caches file listings/downloads at the Cloudflare edge where possible. These are conservative application safeguards, not a guarantee against all R2 operation charges or third-party abuse. Workers Free has a daily request limit; R2 has monthly storage and operation allowances. Check usage and billing in Cloudflare regularly. Do not enable a paid plan or add payment details unless the account owner deliberately accepts that.

The R2 free allowance is currently 10 GB-month of Standard storage, 1 million Class A operations, and 10 million Class B operations per month; Internet egress is free. Usage above these allowances is billable. The Workers Free plan currently includes 100,000 requests per day. Limits can change; confirm current pricing before activating R2.

## Upload behavior

- Large browser uploads are split into 32 MiB multipart chunks.
- The Worker has no small per-file upload cap; the multipart API's part count and Cloudflare request limits still apply.
- The shared page allows uploads and downloads. It intentionally does not expose a public delete control.
- The current shared URL is the website root.

## Node.js/Docker fallback

Requires Node.js 20+.

```sh
cd apex-files
npm install
APEX_ADMIN_TOKEN='replace-with-a-long-random-secret' DATA_DIR='./data' npm start
```

Files and metadata are stored under `DATA_DIR`. For a public server, use persistent storage.

## API on the Node.js server

- `GET /health`
- `GET /api/files`
- `POST /api/files` (multipart field: `file`)
- `GET /api/files/:id/download`
- `POST /api/admin/files` (Bearer token; multipart field: `file`)

GitHub Actions only validates/builds the project; GitHub Actions runners are not a permanent file server.
