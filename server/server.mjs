// Прокси между приложением и Claude API. Ключ Claude живёт только здесь (переменная окружения)
// и никогда не попадает в APK. Приложение отправляет только текст заметки и тип операции:
// ни сумм, ни балансов, ни истории.
import http from 'node:http';
import {
  ASSIST_MAX_BODY_BYTES, MAX_BODY_BYTES, RateLimiter, buildAssistPrompt, buildPrompt, parseAnswer, parseIntent,
  tokensEqual, validateAssistRequest, validateRequest,
} from './lib.mjs';

const API_KEY = process.env.ANTHROPIC_API_KEY;
const APP_TOKEN = process.env.APP_TOKEN;
const MODEL = process.env.LLM_MODEL || 'claude-haiku-5-5';
const PORT = Number(process.env.PORT || 8787);
const limiter = new RateLimiter(Number(process.env.RATE_LIMIT_PER_MIN || 30));

if (!API_KEY || !APP_TOKEN) {
  console.error('Set ANTHROPIC_API_KEY and APP_TOKEN environment variables.');
  process.exit(1);
}

function send(res, status, obj) {
  res.writeHead(status, { 'content-type': 'application/json' });
  res.end(JSON.stringify(obj));
}

function readBody(req, limit = MAX_BODY_BYTES) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on('data', (c) => {
      size += c.length;
      if (size > limit) {
        reject(new Error('too_large'));
        req.destroy();
      } else chunks.push(c);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

async function askAssistant(req) {
  const r = await fetch('https://api.anthropic.com/v1/messages', {
    method: 'POST',
    signal: AbortSignal.timeout(10000),
    headers: { 'content-type': 'application/json', 'x-api-key': API_KEY, 'anthropic-version': '2023-06-01' },
    body: JSON.stringify({
      model: MODEL,
      max_tokens: 300,
      messages: [{ role: 'user', content: buildAssistPrompt(req) }],
    }),
  });
  if (!r.ok) throw new Error('upstream_' + r.status);
  const data = await r.json();
  return parseIntent(data?.content?.[0]?.text, req.accounts.map((a) => a.id));
}

async function askClaude(text, type) {
  const r = await fetch('https://api.anthropic.com/v1/messages', {
    method: 'POST',
    signal: AbortSignal.timeout(8000),
    headers: { 'content-type': 'application/json', 'x-api-key': API_KEY, 'anthropic-version': '2023-06-01' },
    body: JSON.stringify({
      model: MODEL,
      max_tokens: 16,
      messages: [{ role: 'user', content: buildPrompt(text, type) }],
    }),
  });
  if (!r.ok) throw new Error('upstream_' + r.status);
  const data = await r.json();
  return parseAnswer(data?.content?.[0]?.text, type);
}

http
  .createServer(async (req, res) => {
    // Текст пользователя и ключ в журнал не пишем.
    const isAssist = req.url === '/v1/assist';
    if (req.method !== 'POST' || (req.url !== '/v1/categorize' && !isAssist)) return send(res, 404, { error: 'not_found' });
    if (!(await tokensEqual(req.headers['x-app-token'], APP_TOKEN))) return send(res, 401, { error: 'unauthorized' });
    const ip = req.socket.remoteAddress ?? 'unknown';
    if (!limiter.allow(ip)) return send(res, 429, { error: 'rate_limited' });
    let body;
    try {
      body = JSON.parse(await readBody(req, isAssist ? ASSIST_MAX_BODY_BYTES : MAX_BODY_BYTES));
    } catch {
      return send(res, 400, { error: 'bad_body' });
    }
    if (isAssist) {
      const a = validateAssistRequest(body);
      if (!a.ok) return send(res, 400, { error: a.error });
      try {
        return send(res, 200, { intent: await askAssistant(a) });
      } catch {
        return send(res, 502, { error: 'upstream' });
      }
    }
    const v = validateRequest(body);
    if (!v.ok) return send(res, 400, { error: v.error });
    try {
      send(res, 200, { category: await askClaude(v.text, v.type) });
    } catch {
      send(res, 502, { error: 'upstream' });
    }
  })
  .listen(PORT, () => console.log(`voicewallet proxy on :${PORT}`));
