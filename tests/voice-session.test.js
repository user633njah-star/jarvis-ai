import test from 'node:test';
import assert from 'node:assert/strict';
import { createVoiceSession, extractYouTubeQuery, isFirstYouTubeResultRequest, getVisibleYouTubePosition } from '../assets/js/voice-session.js';

test('tap accepts the first command without a list or extra approval', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('নোরা ফাতির গান প্লে করো'), { type: 'execute', commands: ['নোরা ফাতির গান প্লে করো'] });
  assert.deepEqual(session.accept('ইউটিউব খোলো'), { type: 'ignored' });
  assert.deepEqual(session.accept('হে জারভিস ইউটিউব খোলো'), { type: 'execute', commands: ['ইউটিউব খোলো'] });
});

test('wake phrase replies, then immediately executes the next instruction', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('হে জারভিস'), { type: 'wake' });
  assert.deepEqual(session.accept('ফেসবুক ওপেন করো'), { type: 'execute', commands: ['ফেসবুক ওপেন করো'] });
  assert.deepEqual(session.accept('হে জারভিস হোয়াটসঅ্যাপ খোলো'), { type: 'execute', commands: ['হোয়াটসঅ্যাপ খোলো'] });
});

test('listening prompt does not turn on a queue', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('তুমি কি করতে হবে শোনো'), { type: 'ready' });
  assert.deepEqual(session.accept('ইউটিউব খোলো'), { type: 'execute', commands: ['ইউটিউব খোলো'] });
  session.clear();
  assert.deepEqual(session.accept('ইউটিউব খোলো'), { type: 'execute', commands: ['ইউটিউব খোলো'] });
});

test('cancel stops listening without retaining a pending instruction', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('বাতিল'), { type: 'cancel' });
  session.clear();
  assert.deepEqual(session.accept('নোরা ফাতির গান প্লে করো'), { type: 'execute', commands: ['নোরা ফাতির গান প্লে করো'] });
});

test('extract artist or category without treating command words as search terms', () => {
  assert.equal(extractYouTubeQuery('ইউটিউব ওপেন কর ও একটি নোরা ফাতির একটি গান চালু কর'), 'নোরা ফাতির');
  assert.equal(extractYouTubeQuery('ইউটিউব প্লে করে নোরা ফাতির গান লাগাও'), 'নোরা ফাতির');
  assert.equal(extractYouTubeQuery('নোরা ফাতির গান প্লে করো'), 'নোরা ফাতির');
  assert.equal(extractYouTubeQuery('ইউটিউব ওপেন করে রোমান্টিক গান চালু করো'), 'রোমান্টিক');
  assert.equal(extractYouTubeQuery('শংকর গান চালু করো'), 'শংকর');
  assert.equal(extractYouTubeQuery('play arijit singh song'), 'arijit singh');
  assert.equal(extractYouTubeQuery('ইউটিউবে একটি গান চালু করো'), '');
});

test('first video screen action requires an explicit play request', () => {
  assert.equal(isFirstYouTubeResultRequest('প্রথম গানটি প্লে করো'), true);
  assert.equal(isFirstYouTubeResultRequest('প্রথম ভিডিওটি চালু করো'), true);
  assert.equal(isFirstYouTubeResultRequest('প্রথম ফোল্ডার খোলো'), false);
  assert.equal(isFirstYouTubeResultRequest('রোমান্টিক গান চালু করো'), false);
  assert.equal(isFirstYouTubeResultRequest('ইউটিউবে নোরা ফাতেহির প্রথম গান চালু করো'), false);
  assert.equal(isFirstYouTubeResultRequest('স্ক্রিনে থাকা প্রথম ভিডিওটি চালু করো'), true);
});


test('explicit visible second video command is resolved without guessing a search query', () => {
  assert.equal(getVisibleYouTubePosition('স্ক্রিনে থাকা দুই নাম্বার গানটি প্লে করো'), 2);
  assert.equal(getVisibleYouTubePosition('দ্বিতীয় ভিডিওটি চালু করো'), 2);
  assert.equal(getVisibleYouTubePosition('স্ক্রিনে থাকা ২ নম্বর ভিডিও প্লে করো'), 2);
  assert.equal(getVisibleYouTubePosition('নোরা ফাতেহির দ্বিতীয় গান চালু করো'), 0);
  assert.equal(getVisibleYouTubePosition('স্ক্রিনে তিন নাম্বার ভিডিও প্লে করো'), 0);
});
