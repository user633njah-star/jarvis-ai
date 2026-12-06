import test from 'node:test';
import assert from 'node:assert/strict';
import { createVoiceSession, extractYouTubeQuery, isFirstYouTubeResultRequest } from '../assets/js/voice-session.js';

test('queues voice commands until explicit approval', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('তুমি কি করতে হবে শোনো'), { type: 'ready' });
  assert.deepEqual(session.accept('ইউটিউব ওপেন করে রোমান্টিক গান চালু করো'), { type: 'queued', count: 1 });
  assert.deepEqual(session.accept('ফেসবুক ওপেন করো'), { type: 'queued', count: 2 });
  assert.deepEqual(session.accept('এই কাজগুলো করো'), { type: 'execute', commands: ['ইউটিউব ওপেন করে রোমান্টিক গান চালু করো', 'ফেসবুক ওপেন করো'] });
  assert.deepEqual(session.accept('কাজগুলো করো'), { type: 'execute', commands: [] });
});

test('cancel and timeout clear pending instructions', () => {
  const session = createVoiceSession();
  session.accept('শোনো');
  session.accept('ইউটিউব খোলো');
  assert.equal(session.accept('বাতিল').type, 'cancel');
  assert.deepEqual(session.accept('এখন কাজগুলো করো').commands, []);
  session.accept('শোনো');
  session.accept('ইউটিউব খোলো');
  session.clear();
  assert.deepEqual(session.accept('কাজগুলো করো').commands, []);
});

test('extract artist or category without treating command words as search terms', () => {
  assert.equal(extractYouTubeQuery('ইউটিউব ওপেন কর ও একটি নোরা ফাতির একটি গান চালু কর'), 'নোরা ফাতির');
  assert.equal(extractYouTubeQuery('ইউটিউব প্লে করে নোরা ফাতির গান লাগাও'), 'নোরা ফাতির');
  assert.equal(extractYouTubeQuery('ইউটিউব ওপেন করে রোমান্টিক গান চালু করো'), 'রোমান্টিক');
  assert.equal(extractYouTubeQuery('শংকর গান চালু করো'), 'শংকর');
  assert.equal(extractYouTubeQuery('play arijit singh song'), 'arijit singh');
  assert.equal(extractYouTubeQuery('ইউটিউবে একটি গান চালু করো'), '');
});


test('wake phrase triggers a greeting and safe media commands execute immediately', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('হে জারভিস'), { type: 'wake' });
  assert.deepEqual(session.accept('ইউটিউবে নোরা ফাতির গান লাগাও'), { type: 'execute', commands: ['ইউটিউবে নোরা ফাতির গান লাগাও'] });
  assert.deepEqual(session.accept('ইউটিউব খোলো'), { type: 'ignored' });
  assert.deepEqual(session.accept('হে জারভিস প্রথম গানটি প্লে করো'), { type: 'execute', commands: ['প্রথম গানটি প্লে করো'] });
});

test('sensitive actions remain queued for explicit confirmation', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('হে জারভিস হোয়াটসঅ্যাপে মেসেজ পাঠাও'), { type: 'queued', count: 1 });
  assert.deepEqual(session.accept('কাজগুলো করো'), { type: 'execute', commands: ['হোয়াটসঅ্যাপে মেসেজ পাঠাও'] });
});

test('first video screen action requires an explicit play request', () => {
  assert.equal(isFirstYouTubeResultRequest('প্রথম গানটি প্লে করো'), true);
  assert.equal(isFirstYouTubeResultRequest('প্রথম ভিডিওটি চালু করো'), true);
  assert.equal(isFirstYouTubeResultRequest('প্রথম ফোল্ডার খোলো'), false);
  assert.equal(isFirstYouTubeResultRequest('রোমান্টিক গান চালু করো'), false);
  assert.equal(isFirstYouTubeResultRequest('ইউটিউবে নোরা ফাতেহির প্রথম গান চালু করো'), false);
  assert.equal(isFirstYouTubeResultRequest('স্ক্রিনে থাকা প্রথম ভিডিওটি চালু করো'), true);
});
