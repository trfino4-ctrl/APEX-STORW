const PREFIX = "files/";
const PART_SIZE = 32 * 1024 * 1024;
const MAX_PARTS = 10000;
const MAX_FILES = 1000;
const MAX_STORED_BYTES = 8 * 1024 * 1024 * 1024;

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      ...extraHeaders
    }
  });
}

function cleanName(value) {
  const name = String(value || "dosya")
    .replace(/\\/g, "/")
    .split("/")
    .pop()
    .replace(/[\x00-\x1f\x7f]/g, "")
    .replace(/[<>:"|?*]/g, "_")
    .trim()
    .slice(0, 180);
  return name || "dosya";
}

function validId(id) {
  return /^[0-9a-f-]{36}$/i.test(id);
}

function makeFile(object) {
  const id = object.key.slice(PREFIX.length);
  return {
    id,
    name: object.customMetadata?.originalName || id,
    size: object.size,
    uploadedAt: object.customMetadata?.uploadedAt || object.uploaded?.toISOString?.() || null,
    downloadUrl: "/api/files/" + encodeURIComponent(id) + "/download"
  };
}

async function listFiles(bucket) {
  const page = await bucket.list({ prefix: PREFIX, limit: MAX_FILES });
  return page.objects.map(makeFile);
}

async function api(request, env, ctx) {
  const url = new URL(request.url);
  const bucket = env.APEX_FILES_BUCKET;
  if (!bucket) return json({ error: "R2 bucket bağlantısı yapılandırılmadı." }, 503);

  if (request.method === "GET" && url.pathname === "/api/files") {
    const cacheKey = new Request(new URL("/__apex_cache/files", url.origin), { method: "GET" });
    const cached = await caches.default.match(cacheKey);
    if (cached) return cached;
    const files = await listFiles(bucket);
    const response = json({ files });
    response.headers.set("cache-control", "public, max-age=15");
    ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
    return response;
  }

  if (request.method === "POST" && url.pathname === "/api/uploads") {
    let body;
    try { body = await request.json(); } catch { return json({ error: "Geçersiz JSON." }, 400); }
    const size = Number(body.size);
    if (!Number.isSafeInteger(size) || size < 0) return json({ error: "Dosya boyutu geçersiz." }, 400);
    const name = cleanName(body.name);
    const contentType = String(body.contentType || "application/octet-stream").slice(0, 160);
    const current = await bucket.list({ prefix: PREFIX, limit: MAX_FILES });
    if (current.truncated || current.objects.length >= MAX_FILES) {
      return json({ error: "Ücretsiz depolama güvenliği için dosya sayısı sınırına ulaşıldı." }, 507);
    }
    const used = current.objects.reduce((sum, item) => sum + item.size, 0);
    if (size > MAX_STORED_BYTES || used + size > MAX_STORED_BYTES) {
      return json({ error: "APEX FILES ücretsiz depolama koruma sınırına ulaştı." }, 507);
    }
    const id = crypto.randomUUID();
    const key = PREFIX + id;
    const uploadedAt = new Date().toISOString();
    const metadata = {
      httpMetadata: { contentType },
      customMetadata: { originalName: name, uploadedAt }
    };
    if (size === 0) {
      await bucket.put(key, new ArrayBuffer(0), metadata);
      return json({ file: { id, name, size: 0, uploadedAt, downloadUrl: "/api/files/" + id + "/download" } }, 201);
    }
    const partCount = Math.ceil(size / PART_SIZE);
    if (partCount > MAX_PARTS) return json({ error: "Dosya R2 parça sınırını aşıyor." }, 413);
    const upload = await bucket.createMultipartUpload(key, metadata);
    return json({ id, uploadId: upload.uploadId, partSize: PART_SIZE }, 201);
  }

  const partMatch = url.pathname.match(/^\/api\/uploads\/([0-9a-f-]{36})\/part$/i);
  if (request.method === "PUT" && partMatch) {
    const id = partMatch[1];
    const uploadId = url.searchParams.get("uploadId") || "";
    const partNumber = Number(url.searchParams.get("partNumber"));
    if (!validId(id) || !uploadId || !Number.isInteger(partNumber) || partNumber < 1 || partNumber > MAX_PARTS) {
      return json({ error: "Yükleme parçası bilgileri geçersiz." }, 400);
    }
    const bytes = await request.arrayBuffer();
    if (bytes.byteLength > PART_SIZE || bytes.byteLength === 0) return json({ error: "Parça boyutu geçersiz." }, 413);
    const upload = bucket.resumeMultipartUpload(PREFIX + id, uploadId);
    const result = await upload.uploadPart(partNumber, bytes);
    return json({ partNumber: result.partNumber, etag: result.etag });
  }

  const uploadMatch = url.pathname.match(/^\/api\/uploads\/([0-9a-f-]{36})\/(complete|abort)$/i);
  if (uploadMatch && request.method === "POST") {
    const id = uploadMatch[1];
    let body;
    try { body = await request.json(); } catch { return json({ error: "Geçersiz JSON." }, 400); }
    const uploadId = String(body.uploadId || "");
    if (!validId(id) || !uploadId) return json({ error: "Yükleme kimliği geçersiz." }, 400);
    const upload = bucket.resumeMultipartUpload(PREFIX + id, uploadId);
    if (uploadMatch[2] === "abort") {
      await upload.abort();
      return json({ ok: true });
    }
    if (!Array.isArray(body.parts) || body.parts.length < 1 || body.parts.length > MAX_PARTS) {
      return json({ error: "Yükleme parçaları eksik veya geçersiz." }, 400);
    }
    const parts = body.parts.map(part => ({
      partNumber: Number(part.partNumber),
      etag: String(part.etag || "")
    }));
    if (parts.some(part => !Number.isInteger(part.partNumber) || part.partNumber < 1 || part.partNumber > MAX_PARTS || !part.etag)) {
      return json({ error: "Parça listesi geçersiz." }, 400);
    }
    await upload.complete(parts);
    const object = await bucket.head(PREFIX + id);
    if (!object) return json({ error: "Dosya tamamlandı ancak doğrulanamadı." }, 500);
    const file = makeFile(object);
    return json({ file }, 201);
  }

  const downloadMatch = url.pathname.match(/^\/api\/files\/([0-9a-f-]{36})\/download$/i);
  if (request.method === "GET" && downloadMatch) {
    const id = downloadMatch[1];
    if (!validId(id)) return json({ error: "Dosya bulunamadı." }, 404);
    const cacheKey = new Request(new URL("/__apex_cache/download/" + id, url.origin), { method: "GET" });
    const cached = await caches.default.match(cacheKey);
    if (cached) return cached;
    const object = await bucket.get(PREFIX + id);
    if (!object) return json({ error: "Dosya bulunamadı." }, 404);
    const name = cleanName(object.customMetadata?.originalName || id);
    const headers = new Headers();
    object.writeHttpMetadata(headers);
    headers.set("content-type", object.httpMetadata?.contentType || "application/octet-stream");
    headers.set("content-disposition", "attachment; filename*=UTF-8''" + encodeURIComponent(name));
    headers.set("content-length", String(object.size));
    headers.set("cache-control", "public, max-age=3600");
    headers.set("x-content-type-options", "nosniff");
    const response = new Response(object.body, { headers });
    ctx.waitUntil(caches.default.put(cacheKey, response.clone()));
    return response;
  }

  return json({ error: "API endpoint bulunamadı." }, 404);
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (url.pathname === "/health") return json({ status: "ok", service: "APEX FILES", storage: "R2" });
    if (url.pathname.startsWith("/api/")) {
      try { return await api(request, env, ctx); }
      catch (error) {
        return json({ error: "Sunucu işlemi başarısız oldu.", detail: String(error?.message || error).slice(0, 180) }, 500);
      }
    }
    return env.ASSETS.fetch(request);
  }
};
