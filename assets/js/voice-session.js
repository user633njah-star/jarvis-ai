// A tap or wake phrase authorizes one spoken command. There is no task queue.
export function createVoiceSession({ continuous = false } = {}) {
  let armed = true;
  return {
    accept(value) {
      let text = String(value || "").trim();
      if (!text) return { type: "empty" };
      const wake = /^(?:(?:হে|হেই|এই|hey|hi)\s*)?(?:নিও|নিয়ো|নিয়ো|neo|জারভিস|জার্ভিস|যারভিস|jarvis)(?=$|[,।.!?\s])[,।.!?\s]*/i;
      if (wake.test(text)) {
        text = text.replace(wake, "").trim();
        armed = true;
        if (!text) return { type: "wake" };
      }
      const normalized = text.toLowerCase().replace(/[।.!?,]/g, " ").replace(/\s+/g, " ").trim();
      if (/^(বাতিল করো?|বাতিল|থামো|থামিয়ে দাও|cancel|stop)$/.test(normalized)) {
        armed = true;
        return { type: "cancel" };
      }
      if (/^(তুমি )?(কি|কী) করতে হবে (শোনো|শুনো)|^(শোনো|শুনো|আমি যা বলি শোনো)$/.test(normalized)) {
        armed = true;
        return { type: "ready" };
      }
      // Do not execute background conversations after a command; require a
      // new wake phrase (or a fresh tap) for the next instruction.
      if (!armed && !continuous) return { type: "ignored" };
      armed = continuous;
      return { type: "execute", commands: [text] };
    },
    clear() { armed = true; },
  };
}

export function extractYouTubeQuery(input) {
  const words = String(input || "").trim().split(/\s+/);
  const fillers = /^(?:youtube|यूट्यूब|इउट्यूब|ইউটিউব|ইউটিউবে|ইউটিউবের|ইউটিউবটা|অ্যাপ|অ্যাপটি|ওপেন|খোল|খোলো|খুলে|খুলুন|চালু|চালাও|লাগাও|লাগিয়ে|লাগিয়ে|প্লে|বাজাও|শোনাও|খুঁজে|দেখাও|করুন|করো|করে|কর|দাও|দিন|দিয়ে|দিয়েই|তারপর|সার্চ|অনুসন্ধান|ও|এবং|স্ক্রিনে|থাকা|এখানে|ওই|থেকে|নাম্বার|নম্বর|একটি|একটা|যেকোনো|প্রথম|কোনো|কোন|একখানা|এই|এটা|গান|গানটি|গানটা|ভিডিও|ভিডিওটি|ভিডিওটা|রেজাল্ট|রেজাল্টটি|ফলাফল|result|results|মিউজিক|song|music|video|play|the|on|screen|current|this|of|गीत|गाना|वीडियो|संगीत|चलाओ|चालू|बजाओ|खोलो|खोल|करो|पर|स्क्रीन|पहले)$/i;
  return words.map((word) => word.replace(/^[,।:!?]+|[,।:!?]+$/g, ""))
    .filter((word) => word && !fillers.test(word)).join(" ");
}

// Only the first three visible YouTube videos are supported; unknown positions never guess.
export function getVisibleYouTubePosition(text) {
  const input = String(text || "").toLowerCase();
  if (!/গান|ভিডিও|রেজাল্ট|ফলাফল|results?|video|song|गाना|गीत|वीडियो/.test(input) || !/চালু|চালাও|প্লে|play|বাজা|খোল|ওপেন|open|चलाओ|बजाओ|खोलो/.test(input)) return 0;
  const ordinal = /(?:প্রথম|ফার্স্ট|দ্বিতীয়|দ্বিতীয়|তৃতীয়|তৃতীয়|थर्ड|तीसरा|तीसरी|तीसरे|पहला|पहली|दूसरा|दूसरी|दूसरे|third|second|first|(?:^|\s)(?:এক|দুই|তিন|১|২|৩|1|2|3)(?=\s|$))(?:\s*(?:নাম্বার|নম্বর|number|नंबर))?/i;
  const match = input.match(ordinal);
  if (!match) return 0;
  const remainder = input.replace(match[0], " ");
  if (extractYouTubeQuery(remainder)) return 0;
  if (/তিন|তৃতীয়|তৃতীয়|थर्ड|तीसरा|तीसरी|तीसरे|third|৩|3/i.test(match[0])) return 3;
  return /দুই|দ্বিতীয়|দ্বিতীয়|दूसरा|दूसरी|दूसरे|second|২|2/i.test(match[0]) ? 2 : 1;
}

export function isFirstYouTubeResultRequest(text) {
  return getVisibleYouTubePosition(text) === 1;
}

// Explicit, bounded screen requests only; never send screen contents to an AI provider.
export function getScreenReadMode(text) {
  const input = String(text || "").toLowerCase();
  if (!/স্ক্রিন|স্ক্রীন|screen|स्क्रीन|पर्दे/.test(input)) return null;
  if (!/পড়|পড়|শোনাও|বলো|বলুন|বলে|নাম বল|কি কি|কী কী|read|tell|list|what|पढ़|बताओ|बताएं/.test(input)) return null;
  if (/বাটন|বোতাম|button|बटन/.test(input)) return "buttons";
  if (/গান|ভিডিও|song|video|गाना|गीत|वीडियो/.test(input)) return "songs";
  return "text";
}
export function isScreenReadRequest(text) { return getScreenReadMode(text) !== null; }

export function parseScreenScroll(text) {
  const input = String(text || "").toLowerCase();
  if (!/স্ক্রল|scroll|स्क्रॉल/.test(input)) return null;
  if (/নিচে|নিচের|down|नीचे/.test(input)) return "down";
  if (/উপরে|উপরের|up|ऊपर/.test(input)) return "up";
  return null;
}

// A specific button and an explicit click verb are required. Empty label means
// "this button"; native code resolves it only when the prior result was unique.
export function parseScreenButtonClick(text) {
  const input = String(text || "").trim().replace(/[।.!?]+$/g, "").trim();
  if (!/ক্লিক|চাপ|click|press|tap|दबा|क्लिक/i.test(input) || !/বাটন|বোতাম|button|बटन/i.test(input)) return null;
  if (/^(?:স্ক্রিনে\s*)?(?:এই|ওই|সেই|এটা|this|that|यह|इस)\s*(?:বাটন|বোতাম|button|बटन)/i.test(input)) return { label: "" };
  let match = input.match(/^(?:স্ক্রিনে\s*)?(.+?)\s*(?:বাটন(?:ে|টা|টি)?|বোতাম(?:ে|টা|টি)?)\s*(?:এ|তে)?\s*(?:ক্লিক|চাপ)/i);
  if (!match) match = input.match(/^(?:click|press|tap)\s+(?:the\s+)?(.+?)\s+button$/i);
  if (!match) return null;
  const label = match[1].trim().replace(/^["“']|["”']$/g, "").trim();
  return label ? { label } : null;
}

// Global navigation must be an explicit, complete command; do not infer "here".
export function parseSystemNavigation(value) {
  const text = String(value || "").toLowerCase().replace(/[।.!?,]/g, " ").replace(/\s+/g, " ").trim();
  if (/^(?:হোম(?:ে| স্ক্রিনে)? (?:যাও|যান|চলে যাও)|হোম বাটন চাপ(?:ো|ুন)?|go home|home screen|होम (?:जाओ|जाएं))$/.test(text)) return "home";
  if (/^(?:পেছনে (?:যাও|যান)|আগের স্ক্রিনে (?:যাও|যান)|ব্যাক (?:করো|যাও|চাপো)|go back|press back|back|वापस जाओ)$/.test(text)) return "back";
  return null;
}

// Navigation only: do not interpret message composition or sending as opening Messenger.
export function parseMessengerNavigation(value) {
  const text = String(value || "").toLowerCase().trim();
  if (!text || /[?？]|পারবে|পারো|সক্ষম|can you|could you/.test(text) || /whats?app|হোয়াটস|হোয়াটস|ওয়াটস|পাঠা|পাঠাও|লিখে|লিখো|লেখো|send|compose|reply|भेज|लिख/.test(text)) return null;
  if (!/(?:ঢোক|ঢুক|যাও|খোল|খুল|ওপেন|চালু|প্রবেশ|open|launch|go to|enter|खोल|जाओ)/i.test(text)) return null;
  if (/মেসেঞ্জার|messenger|मैसेंजर/.test(text)) return "messenger";
  if (/(?:মেসেজ|ম্যাসেজ|বার্তা|ইনবক্স|messages?|inbox|संदेश)/.test(text) && /অপশন|option|বিভাগ|section|খোল|খুল|ঢোক|ঢুক|open|जाओ|खोल/.test(text)) return "messages";
  return null;
}

export function parseSocialAppLaunch(value) {
  const text = String(value || "").toLowerCase().trim();
  if (/[?？]|পারবে|পারো|সক্ষম|can you|could you/.test(text) || !/(?:খোল|খুল|ওপেন|চালু কর|open|launch|खोल)/.test(text)) return null;
  if (/(?:গান|ভিডিও|song|video|গজল|music|गाना|गीत|वीडियो|মেসেঞ্জার|messenger|মেসেজ|message|বার্তা|inbox)/.test(text)) return null;
  if (/ফেসবুক|ফেইসবুক|facebook/.test(text)) return "facebook";
  if (/ইউটিউব|youtube|यूट्यूब/.test(text)) return "youtube";
  return null;
}

// Unresolved ordinals must not fall through into a search that plays the wrong video.
export function hasUnresolvedVideoOrdinal(value) {
  const text = String(value || "").toLowerCase();
  return /গান|ভিডিও|রেজাল্ট|ফলাফল|results?|song|video|गाना|गीत|वीडियो/.test(text)
    && /চালু|চালাও|প্লে|play|বাজা|খোল|ওপেন|open|चलाओ|बजाओ|खोलो/.test(text)
    && /প্রথম|দ্বিতীয়|দ্বিতীয়|তৃতীয়|তৃতীয়|চতুর্থ|first|second|third|fourth|पहला|दूसर|तीसर|चौथ|(?:^|\s)(?:এক|দুই|তিন|চার|[০-৯0-9]+)(?:\s*(?:নাম্বার|নম্বর|number|नंबर))?(?=\s|$)/.test(text)
    && getVisibleYouTubePosition(text) === 0;
}

// Only Facebook's visible navigation buttons; never infer the profile or target of a post.
export function parseFacebookSection(value) {
  const text = String(value || "").toLowerCase().trim();
  if (!text || /[?？]|পারবে|পারো|can you|could you|পাঠা|লিখে|ডিলিট|delete|send/.test(text)) return null;
  if (!/(ঢোক|ঢুক|যাও|খোল|খুল|ওপেন|চালু|চাপ|ক্লিক|open|go to|click|खोल)/.test(text)) return null;
  if (/নোটিফিকেশন|notifications?/.test(text)) return "notifications";
  if (/প্রোফাইল|profile/.test(text) && /(?:ফেসবুক|ফেইসবুক|facebook|আমার|my)/.test(text)) return "profile";
  return null;
}
