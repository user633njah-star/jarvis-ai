import test from 'node:test';
import assert from 'node:assert/strict';
import { createVoiceSession, extractYouTubeQuery, isFirstYouTubeResultRequest, getVisibleYouTubePosition, isScreenReadRequest } from '../assets/js/voice-session.js';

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
  assert.equal(extractYouTubeQuery('यूट्यूब नोरा गाना चलाओ'), 'नोरा');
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
  assert.equal(getVisibleYouTubePosition('play second video on screen'), 2);
  assert.equal(getVisibleYouTubePosition('स्क्रीन पर दूसरी वीडियो चलाओ'), 2);
  assert.equal(getVisibleYouTubePosition('নোরা ফাতেহির দ্বিতীয় গান চালু করো'), 0);
  assert.equal(getVisibleYouTubePosition('স্ক্রিনে চার নাম্বার ভিডিও প্লে করো'), 0);
});


test('Neo is recognized during an active session with or without a prefix', () => {
  const session = createVoiceSession();
  assert.deepEqual(session.accept('হে নিও'), { type: 'wake' });
  assert.deepEqual(session.accept('ইউটিউব ওপেন করো'), { type: 'execute', commands: ['ইউটিউব ওপেন করো'] });
  session.clear();
  assert.deepEqual(session.accept('নিও আমার ইউটিউব ওপেন করো'), { type: 'execute', commands: ['আমার ইউটিউব ওপেন করো'] });
  session.clear();
  assert.deepEqual(session.accept('Hey Neo'), { type: 'wake' });
});

test('screen read is an explicit instruction, not a generic screen command', () => {
  assert.equal(isScreenReadRequest('আমার স্ক্রিনে যে লেখাটা আছে আমাকে পড়ে শোনাও'), true);
  assert.equal(isScreenReadRequest('read the screen'), true);
  assert.equal(isScreenReadRequest('स्क्रीन पढ़ो'), true);
  assert.equal(isScreenReadRequest('স্ক্রিনের দুই নম্বর গান প্লে করো'), false);
});

test('specific screen questions are routed locally rather than to an AI', async () => {
  const { getScreenReadMode } = await import('../assets/js/voice-session.js');
  assert.equal(getScreenReadMode('স্ক্রিনে কি কি গান রয়েছে আমাকে নাম বল'), 'songs');
  assert.equal(getScreenReadMode('স্ক্রিনে কি কি বাটন রয়েছে নাম বল'), 'buttons');
  assert.equal(getScreenReadMode('স্ক্রিনের লেখাগুলো পড়ে শোনাও'), 'text');
  assert.equal(getScreenReadMode('স্ক্রিনে থাকা গান চালাও'), null);
  assert.equal(getScreenReadMode('what buttons are on the screen'), 'buttons');
});

test('screen actions require explicit direction and precise button intent', async () => {
  const { parseScreenScroll, parseScreenButtonClick } = await import('../assets/js/voice-session.js');
  assert.equal(parseScreenScroll('একটু নিচে স্ক্রল করো'), 'down');
  assert.equal(parseScreenScroll('উপরে স্ক্রল করো'), 'up');
  assert.equal(parseScreenScroll('স্ক্রল করো'), null);
  assert.deepEqual(parseScreenButtonClick('এই বাটনে ক্লিক করো'), { label: '' });
  assert.deepEqual(parseScreenButtonClick('সার্চ বাটনে ক্লিক করো'), { label: 'সার্চ' });
  assert.deepEqual(parseScreenButtonClick('click the Search button'), { label: 'Search' });
  assert.equal(parseScreenButtonClick('স্ক্রিনে কি কি বাটন রয়েছে'), null);
});

test('continuous phone session accepts successive turns without another wake', () => {
  const session = createVoiceSession({ continuous: true });
  assert.deepEqual(session.accept('ইউটিউব খোলো'), { type: 'execute', commands: ['ইউটিউব খোলো'] });
  assert.deepEqual(session.accept('আমাকে একটি গল্প বলো'), { type: 'execute', commands: ['আমাকে একটি গল্প বলো'] });
  assert.deepEqual(session.accept('নিচে স্ক্রল করো'), { type: 'execute', commands: ['নিচে স্ক্রল করো'] });
  assert.equal(session.accept('থামো').type, 'cancel');
});

test('home and back require explicit navigation commands', async () => {
  const { parseSystemNavigation } = await import('../assets/js/voice-session.js');
  assert.equal(parseSystemNavigation('হোমে যাও'), 'home');
  assert.equal(parseSystemNavigation('go home'), 'home');
  assert.equal(parseSystemNavigation('পেছনে যাও'), 'back');
  assert.equal(parseSystemNavigation('go back'), 'back');
  assert.equal(parseSystemNavigation('হোমে কী আছে'), null);
  assert.equal(parseSystemNavigation('এখানে চাপো'), null);
});


test('only explicit visible third video is selected, never an artist search', () => {
  assert.equal(getVisibleYouTubePosition('ইউটিউবের তিন নাম্বার গানটি চালু করো'), 3);
  assert.equal(getVisibleYouTubePosition('স্ক্রিনে থাকা ৩ নম্বর ভিডিও প্লে করো'), 3);
  assert.equal(getVisibleYouTubePosition('তৃতীয় গানটি চালু করো'), 3);
  assert.equal(getVisibleYouTubePosition('play third video on screen'), 3);
  assert.equal(getVisibleYouTubePosition('स्क्रीन पर तीसरी वीडियो चलाओ'), 3);
  assert.equal(getVisibleYouTubePosition('নোরা ফাতেহির তৃতীয় গান চালু করো'), 0);
  assert.equal(getVisibleYouTubePosition('চতুর্থ গান চালু করো'), 0);
});

test('messenger and social app navigation require explicit, safe intent', async () => {
  const { parseMessengerNavigation, parseSocialAppLaunch } = await import('../assets/js/voice-session.js');
  assert.equal(parseMessengerNavigation('মেসেঞ্জারে ঢোকো'), 'messenger');
  assert.equal(parseMessengerNavigation('ফেসবুকে মেসেজ অপশনে ঢুকো'), 'messages');
  assert.equal(parseMessengerNavigation('open messenger'), 'messenger');
  assert.equal(parseMessengerNavigation('হোয়াটসঅ্যাপের মেসেজ অপশন খোলো'), null);
  assert.equal(parseMessengerNavigation('মেসেঞ্জারে মেসেজ পাঠাও'), null);
  assert.equal(parseMessengerNavigation('মেসেঞ্জার খুলতে পারবে?'), null);
  assert.equal(parseSocialAppLaunch('ফেসবুক ওপেন করো'), 'facebook');
  assert.equal(parseSocialAppLaunch('ইউটিউব চালু করো'), 'youtube');
  assert.equal(parseSocialAppLaunch('ফেসবুক খুলতে পারবে?'), null);
  assert.equal(parseSocialAppLaunch('ইউটিউবে তৃতীয় গান চালু করো'), null);
});

test('unresolved video numbers are not treated as an automatic search', async () => {
  const { hasUnresolvedVideoOrdinal } = await import('../assets/js/voice-session.js');
  assert.equal(hasUnresolvedVideoOrdinal('নোরা ফাতেহির তৃতীয় গান চালু করো'), true);
  assert.equal(hasUnresolvedVideoOrdinal('স্ক্রিনে চার নাম্বার ভিডিও চালু করো'), true);
  assert.equal(hasUnresolvedVideoOrdinal('তিন নাম্বার গান চালু করো'), false);
  assert.equal(hasUnresolvedVideoOrdinal('নোরা ফাতেহির গান চালু করো'), false);
});

test('result aliases route to visible YouTube results without guessing an artist', () => {
  assert.equal(getVisibleYouTubePosition('দুই নাম্বার রেজাল্ট ওপেন করো'), 2);
  assert.equal(getVisibleYouTubePosition('তিন নম্বর রেজাল্টটি খোলো'), 3);
  assert.equal(getVisibleYouTubePosition('প্রথম রেজাল্ট চালু করো'), 1);
  assert.equal(getVisibleYouTubePosition('নোরা ফাতেহির তিন নাম্বার রেজাল্ট চালু করো'), 0);
});

test('Facebook section navigation requires an explicit command and self profile', async () => {
  const { parseFacebookSection } = await import('../assets/js/voice-session.js');
  assert.equal(parseFacebookSection('নোটিফিকেশন বাটনে যাও'), 'notifications');
  assert.equal(parseFacebookSection('ফেসবুকে গিয়ে আমার প্রোফাইল ওপেন করো'), 'profile');
  assert.equal(parseFacebookSection('আমার প্রোফাইল খোলো'), 'profile');
  assert.equal(parseFacebookSection('অন্যের প্রোফাইল খোলো'), null);
  assert.equal(parseFacebookSection('প্রোফাইল খুলতে পারবে?'), null);
});
