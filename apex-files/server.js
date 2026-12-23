const express = require('express');
const multer = require('multer');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const app = express();
const PORT = Number(process.env.PORT || 3000);
const DATA_DIR = path.resolve(process.env.DATA_DIR || './data');
const FILE_DIR = path.join(DATA_DIR, 'files');
const META_FILE = path.join(DATA_DIR, 'files.json');
const ADMIN_TOKEN = process.env.APEX_ADMIN_TOKEN || '';

fs.mkdirSync(FILE_DIR, { recursive: true });
if (!fs.existsSync(META_FILE)) fs.writeFileSync(META_FILE, '[]', { flag: 'wx' });

function readFiles() {
  try {
    const value = JSON.parse(fs.readFileSync(META_FILE, 'utf8'));
    return Array.isArray(value) ? value : [];
  } catch {
    return [];
  }
}
function writeFiles(items) {
  const temp = META_FILE + '.tmp';
  fs.writeFileSync(temp, JSON.stringify(items, null, 2));
  fs.renameSync(temp, META_FILE);
}
function safeName(name) {
  const base = path.basename(String(name || 'file').replace(/\\/g, '/'));
  return base.replace(/[\x00-\x1f<>:"|?*]/g, '_').slice(0, 240) || 'file';
}
function adminOnly(req, res, next) {
  if (!ADMIN_TOKEN) return res.status(503).json({ error: 'Admin upload is not configured. Set APEX_ADMIN_TOKEN on the server.' });
  const supplied = (req.get('authorization') || '').replace(/^Bearer\s+/i, '');
  if (!supplied || supplied.length !== ADMIN_TOKEN.length ||
      !crypto.timingSafeEqual(Buffer.from(supplied), Buffer.from(ADMIN_TOKEN))) {
    return res.status(401).json({ error: 'Admin authorization required.' });
  }
  next();
}
const storage = multer.diskStorage({
  destination: (_req, _file, cb) => cb(null, FILE_DIR),
  filename: (_req, _file, cb) => cb(null, crypto.randomUUID())
});
const upload = multer({ storage });

app.disable('x-powered-by');
app.use(express.static(path.join(__dirname, 'public'), { extensions: ['html'] }));
app.get('/', (_req, res) => res.sendFile(path.join(__dirname, 'public', 'index.html')));

app.get('/api/files', (_req, res) => {
  const files = readFiles().map(({ id, name, size, uploadedAt }) => ({
    id, name, size, uploadedAt, downloadUrl: '/api/files/' + encodeURIComponent(id) + '/download'
  }));
  res.json({ files });
});

function saveUploaded(req, res) {
  if (!req.file) return res.status(400).json({ error: 'Choose a file first.' });
  const item = {
    id: req.file.filename,
    name: safeName(req.file.originalname),
    size: req.file.size,
    uploadedAt: new Date().toISOString()
  };
  const items = readFiles();
  items.push(item);
  writeFiles(items);
  res.status(201).json({ file: { ...item, downloadUrl: '/api/files/' + item.id + '/download' } });
}

// Public uploads: anyone who has the shared page URL can upload.
app.post('/api/files', upload.single('file'), saveUploaded);
// Private assistant/administrator upload endpoint. Send Authorization: Bearer <APEX_ADMIN_TOKEN>.
app.post('/api/admin/files', adminOnly, upload.single('file'), saveUploaded);

app.get('/api/files/:id/download', (req, res) => {
  const item = readFiles().find(file => file.id === req.params.id);
  if (!item) return res.status(404).json({ error: 'File not found.' });
  const filePath = path.join(FILE_DIR, item.id);
  if (!fs.existsSync(filePath)) return res.status(404).json({ error: 'Stored file is missing.' });
  res.download(filePath, item.name);
});

app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'APEX FILES' }));

app.listen(PORT, '0.0.0.0', () => {
  console.log('APEX FILES listening on port ' + PORT);
  console.log('Persistent data directory: ' + DATA_DIR);
});
