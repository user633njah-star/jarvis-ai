import test from 'node:test';
import assert from 'node:assert/strict';
import { askSmartAI, exportBrainJSON } from '../assets/js/assistant-brain.js';

const brain = { assistantName: 'জারভিস', ownerName: 'স্যার', provider: 'gemini', geminiKey: 'example-only-not-a-key', groqKey: 'example-groq', memories: [] };

test('Gemini requests use a header, not a URL query parameter', async () => {
  const original = globalThis.fetch;
  let calls = 0;
  try {
    globalThis.fetch = async (url, options) => {
      calls++;
      assert.match(url, /^https:\/\/generativelanguage\.googleapis\.com\//);
      assert.ok(!url.includes(brain.geminiKey));
      assert.equal(options.headers['x-goog-api-key'], brain.geminiKey);
      return { ok: true, json: async () => ({ candidates: [{ content: { parts: [{ text: 'উত্তর' }] } }] }) };
    };
    assert.equal((await askSmartAI('প্রশ্ন', brain)).text, 'উত্তর');
    assert.equal(calls, 1);
  } finally { globalThis.fetch = original; }
});

test('Gemini failures do not forward private prompts to another provider', async () => {
  const original = globalThis.fetch;
  let calls = 0;
  try {
    globalThis.fetch = async () => { calls++; return { ok: false }; };
    const result = await askSmartAI('ব্যক্তিগত প্রশ্ন', brain);
    assert.equal(calls, 1);
    assert.equal(result.source, 'Gemini AI');
    assert.match(result.text, /উত্তর পাওয়া যায়নি/);
  } finally { globalThis.fetch = original; }
});

test('brain backups exclude API keys', () => {
  const backup = exportBrainJSON(brain);
  assert.ok(!backup.includes(brain.geminiKey));
  assert.ok(!backup.includes(brain.groqKey));
  assert.equal(JSON.parse(backup).provider, 'gemini');
});

test('unavailable providers report inability to answer without inventing a cause', async () => {
  const original = globalThis.fetch;
  try {
    globalThis.fetch = async () => { throw new Error('unavailable'); };
    const result = await askSmartAI('আজ কী শিখব', { ...brain, provider: 'auto', geminiKey: '', groqKey: '' });
    assert.match(result.text, /উত্তর এখন দিতে পারছি না/);
    assert.doesNotMatch(result.text, /বুঝতে পেরেছি|ধীরগতি|লোকাল ব্রেন/);
  } finally { globalThis.fetch = original; }
});
