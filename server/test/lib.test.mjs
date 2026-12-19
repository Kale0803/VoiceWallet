import test from 'node:test';
import assert from 'node:assert/strict';
import { RateLimiter, buildPrompt, parseAnswer, tokensEqual, validateRequest } from '../lib.mjs';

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
