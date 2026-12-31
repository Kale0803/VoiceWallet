import test from 'node:test';
import assert from 'node:assert/strict';
import {
  RateLimiter, buildAssistPrompt, buildPrompt, parseAnswer, parseIntent, tokensEqual, validateAssistRequest, validateRequest,
} from '../lib.mjs';

test('validateRequest accepts a normal note', () => {
  assert.deepEqual(validateRequest({ text: '  такси  ', type: 'EXPENSE' }), { ok: true, text: 'такси', type: 'EXPENSE' });
});

test('validateRequest rejects bad input', () => {
  assert.equal(validateRequest(null).ok, false);
  assert.equal(validateRequest([]).ok, false);
  assert.equal(validateRequest({ text: '', type: 'EXPENSE' }).ok, false);
  assert.equal(validateRequest({ text: 'x'.repeat(201), type: 'EXPENSE' }).ok, false);
  assert.equal(validateRequest({ text: 'a', type: 'TRANSFER' }).ok, false);
  assert.equal(validateRequest({ text: 5, type: 'EXPENSE' }).ok, false);
});

test('prompt contains only note and allowed keys, no money data', () => {
  const p = buildPrompt('кофе', 'EXPENSE');
  assert.match(p, /кофе/);
  assert.match(p, /food/);
  assert.doesNotMatch(p, /income|salary/i);
});

test('parseAnswer only returns whitelisted keys', () => {
  assert.equal(parseAnswer(' Food ', 'EXPENSE'), 'food');
  assert.equal(parseAnswer('I think transport.', 'EXPENSE'), 'transport');
  assert.equal(parseAnswer('salary', 'EXPENSE'), null); // ключ чужого типа
  assert.equal(parseAnswer('DROP TABLE transactions', 'EXPENSE'), null);
  assert.equal(parseAnswer(undefined, 'INCOME'), null);
});

test('tokensEqual', async () => {
  assert.equal(await tokensEqual('abc', 'abc'), true);
  assert.equal(await tokensEqual('abc', 'abd'), false);
  assert.equal(await tokensEqual('abc', undefined), false);
});

test('rate limiter blocks after the limit and recovers', () => {
  let t = 0;
  const rl = new RateLimiter(2, 1000, () => t);
  assert.equal(rl.allow('a'), true);
  assert.equal(rl.allow('a'), true);
  assert.equal(rl.allow('a'), false);
  assert.equal(rl.allow('b'), true);
  t = 1500;
  assert.equal(rl.allow('a'), true);
});

const okReq = { text: 'кофе 250 с симбанка', lang: 'ru', today: '2026-12-20', accounts: [{ id: 2, names: ['Simbank', 'симбанк'] }, { id: 1, names: ['Наличные'] }] };

test('validateAssistRequest accepts a normal request and rejects bad ones', () => {
  assert.equal(validateAssistRequest(okReq).ok, true);
  assert.equal(validateAssistRequest({ ...okReq, text: '' }).ok, false);
  assert.equal(validateAssistRequest({ ...okReq, text: 'x'.repeat(301) }).ok, false);
  assert.equal(validateAssistRequest({ ...okReq, lang: 'ky' }).ok, true);
  assert.equal(validateAssistRequest({ ...okReq, lang: 'de' }).ok, false);
  assert.equal(validateAssistRequest({ ...okReq, today: 'вчера' }).ok, false);
  assert.equal(validateAssistRequest({ ...okReq, accounts: [] }).ok, false);
  assert.equal(validateAssistRequest({ ...okReq, accounts: [{ id: -1, names: [] }] }).ok, false);
});

test('assist request carries no balances or history by contract: extra fields are dropped', () => {
  const v = validateAssistRequest({ ...okReq, balance: 999, history: [1], accounts: [{ id: 1, names: ['A'], balance: 5 }] });
  assert.equal(v.ok, true);
  assert.deepEqual(Object.keys(v).sort(), ['accounts', 'lang', 'ok', 'text', 'today']);
  assert.deepEqual(v.accounts, [{ id: 1, names: ['A'] }]);
});

test('buildAssistPrompt marks the message as untrusted and lists account ids', () => {
  const p = buildAssistPrompt(validateAssistRequest(okReq));
  assert.match(p, /untrusted/);
  assert.match(p, /2: Simbank \/ симбанк/);
});

test('parseIntent keeps a valid add_transaction and converts nothing dangerous', () => {
  const a = '```json\n{"action":"add_transaction","type":"EXPENSE","amount":250,"note":"кофе","days_ago":0,"account_id":2}\n```';
  assert.deepEqual(parseIntent(a, [1, 2]), { action: 'add_transaction', type: 'EXPENSE', amount: 250, note: 'кофе', days_ago: 0, account_id: 2 });
});

test('parseIntent drops account ids that were not offered', () => {
  const a = '{"action":"add_transaction","type":"EXPENSE","amount":10,"account_id":99}';
  assert.equal(parseIntent(a, [1, 2]).account_id, null);
});

test('parseIntent rejects unknown actions, SQL-like fields and garbage', () => {
  assert.deepEqual(parseIntent('{"action":"drop_table"}', [1]), { action: 'unknown' });
  assert.deepEqual(parseIntent('{"action":"sql","query":"DELETE FROM transactions"}', [1]), { action: 'unknown' });
  assert.deepEqual(parseIntent('not json', [1]), { action: 'unknown' });
  assert.deepEqual(parseIntent(null, [1]), { action: 'unknown' });
  const out = parseIntent('{"action":"query_total_balance","sql":"DELETE FROM x"}', [1]);
  assert.deepEqual(out, { action: 'query_total_balance' });
});

test('parseIntent bounds amounts, days and periods', () => {
  assert.equal(parseIntent('{"action":"add_transaction","type":"INCOME","amount":-5}', [1]).amount, null);
  assert.equal(parseIntent('{"action":"add_transaction","type":"INCOME","amount":1e12}', [1]).amount, null);
  assert.equal(parseIntent('{"action":"add_transaction","type":"INCOME","amount":5,"days_ago":9999}', [1]).days_ago, 365);
  assert.equal(parseIntent('{"action":"add_transaction","type":"LOAN","amount":5}', [1]).action, 'unknown');
  assert.equal(parseIntent('{"action":"query_spent","period":"FOREVER"}', [1]).period, 'THIS_MONTH');
});

test('parseIntent: transfer to the same account is not accepted as a pair', () => {
  const out = parseIntent('{"action":"transfer","amount":100,"from_account_id":2,"to_account_id":2}', [1, 2]);
  assert.equal(out.from_account_id, null);
  assert.equal(out.to_account_id, null);
});

test('parseIntent validates compare_months month format', () => {
  assert.deepEqual(parseIntent('{"action":"compare_months","month_a":"2026-11","month_b":"2026-12"}', [1]), { action: 'compare_months', month_a: '2026-11', month_b: '2026-12' });
  assert.deepEqual(parseIntent('{"action":"compare_months","month_a":"2026-13","month_b":"x"}', [1]), { action: 'compare_months' });
});
