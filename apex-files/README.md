# APEX FILES

Self-hosted public file-sharing service. The UI keeps the black/purple APEX FILES design. Anyone with the site URL can upload files and download files already stored in the shared space.

## Run locally or on a persistent host

Requires Node.js 20+.

```sh
cd apex-files
npm install
APEX_ADMIN_TOKEN='replace-with-a-long-random-secret' DATA_DIR='./data' npm start
```

Open `http://localhost:3000`.

## Storage and large uploads

Files and metadata are stored under `DATA_DIR` (default: `./data`). Mount this directory to persistent disk storage when deploying. The application does not impose an application-level file-size limit; actual limits depend on available disk space, host/proxy request limits, timeouts and network reliability. Use a host that supports large request bodies and persistent volumes for large PKG/ZIP/video files.

## API

- `GET /health` — health check.
- `GET /api/files` — list shared files.
- `POST /api/files` — public upload; multipart form field: `file`.
- `GET /api/files/:id/download` — download a stored file.
- `POST /api/admin/files` — admin upload; multipart form field: `file`, header `Authorization: Bearer <APEX_ADMIN_TOKEN>`.

Set `APEX_ADMIN_TOKEN` as a secret environment variable on the host. Never commit it to GitHub. The admin endpoint is for a trusted operator integration; it is not exposed as a token field in the public page.

## GitHub Actions

The workflow in `.github/workflows/apex-files.yml` runs syntax and dependency checks. GitHub Actions runners are temporary: they can test/build the server but cannot host a continuously running server or provide durable file storage. Deploy this container to a persistent Node.js/Docker host with a mounted volume to make the public URL live.
