// Чистая логика прокси: проверка запроса, промпт, разбор ответа, ограничение частоты.
// Без сети и побочных эффектов, поэтому покрыта тестами.

export const KEYS = {
  EXPENSE: ['food', 'transport', 'home', 'health', 'fun', 'shopping', 'bills', 'education', 'other_expense'],
  INCOME: ['salary', 'gift', 'freelance', 'other_income'],
};

export const MAX_TEXT = 200;
export const MAX_BODY_BYTES = 2048;

/** Возвращает { ok: true, text, type } или { ok: false, error }. */
export function validateRequest(body) {
  if (body === null || typeof body !== 'object' || Array.isArray(body)) return { ok: false, error: 'bad_body' };
  const { text, type } = body;
  if (typeof text !== 'string') return { ok: false, error: 'bad_text' };
  const clean = text.trim();
  if (clean.length === 0 || clean.length > MAX_TEXT) return { ok: false, error: 'bad_text' };
  if (type !== 'EXPENSE' && type !== 'INCOME') return { ok: false, error: 'bad_type' };
  return { ok: true, text: clean, type };
}

export function buildPrompt(text, type) {
  return [
    'Classify this personal finance note into exactly one category key.',
    `Allowed keys: ${KEYS[type].join(', ')}`,
    `Note (Russian, Kyrgyz or English): ${text}`,
    'Answer with the key only.',
  ].join('\n');
}

/** Модель отвечает текстом; принимаем только ключ из белого списка, иначе null. */
export function parseAnswer(answer, type) {
  if (typeof answer !== 'string') return null;
  const a = answer.trim().toLowerCase();
  const keys = KEYS[type];
  return keys.find((k) => k === a) ?? keys.find((k) => a.includes(k)) ?? null;
}

/** Постоянное по времени сравнение токенов. */
export async function tokensEqual(a, b) {
  const { timingSafeEqual } = await import('node:crypto');
  const ba = Buffer.from(String(a ?? ''));
  const bb = Buffer.from(String(b ?? ''));
  return ba.length === bb.length && timingSafeEqual(ba, bb);
}

export class RateLimiter {
  constructor(limit, windowMs = 60_000, now = () => Date.now()) {
    this.limit = limit;
    this.windowMs = windowMs;
    this.now = now;
    this.hits = new Map();
  }
  /** true — запрос разрешён. */
  allow(id) {
    const t = this.now();
    const recent = (this.hits.get(id) ?? []).filter((x) => t - x < this.windowMs);
    if (recent.length >= this.limit) {
      this.hits.set(id, recent);
      return false;
    }
    recent.push(t);
    this.hits.set(id, recent);
    return true;
  }
}
