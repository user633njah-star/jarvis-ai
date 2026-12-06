// A tap or wake phrase authorizes one spoken command. There is no task queue.
export function createVoiceSession() {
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
      if (!armed) return { type: "ignored" };
      armed = false;
      return { type: "execute", commands: [text] };
    },
    clear() { armed = true; },
  };
}

export function extractYouTubeQuery(input) {
  const words = String(input || "").trim().split(/\s+/);
  const fillers = /^(?:youtube|यूट्यूब|इउट्यूब|ইউটিউব|ইউটিউবে|ইউটিউবটা|অ্যাপ|অ্যাপটি|ওপেন|খোল|খোলো|খুলে|খুলুন|চালু|চালাও|লাগাও|লাগিয়ে|লাগিয়ে|প্লে|বাজাও|শোনাও|খুঁজে|দেখাও|করুন|করো|করে|কর|দাও|দিন|দিয়ে|দিয়েই|তারপর|সার্চ|অনুসন্ধান|ও|এবং|স্ক্রিনে|থাকা|এখানে|ওই|থেকে|একটি|একটা|যেকোনো|প্রথম|কোনো|কোন|একখানা|এই|এটা|গান|গানটি|গানটা|ভিডিও|ভিডিওটি|ভিডিওটা|মিউজিক|song|music|video|play|the|on|screen|current|this|of|गीत|गाना|वीडियो|संगीत|चलाओ|चालू|बजाओ|खोलो|खोल|करो|पर|स्क्रीन|पहले)$/i;
  return words.map((word) => word.replace(/^[,।:!?]+|[,।:!?]+$/g, ""))
    .filter((word) => word && !fillers.test(word)).join(" ");
}

// Only first/second visible YouTube videos are supported; unknown positions never guess.
export function getVisibleYouTubePosition(text) {
  const input = String(text || "").toLowerCase();
  if (!/গান|ভিডিও|video|song|गाना|गीत|वीडियो/.test(input) || !/চালু|চালাও|প্লে|play|বাজা|খোল|चलाओ|बजाओ|खोलो/.test(input)) return 0;
  const ordinal = /(?:প্রথম|ফার্স্ট|দ্বিতীয়|দ্বিতীয়|पहला|पहली|दूसरा|दूसरी|दूसरे|second|first|(?:^|\s)(?:এক|দুই|১|২|1|2)(?=\s|$))(?:\s*(?:নাম্বার|নম্বর|number|नंबर))?/i;
  const match = input.match(ordinal);
  if (!match) return 0;
  const remainder = input.replace(match[0], " ");
  if (extractYouTubeQuery(remainder)) return 0;
  return /দুই|দ্বিতীয়|দ্বিতীয়|दूसरा|दूसरी|दूसरे|second|২|2/i.test(match[0]) ? 2 : 1;
}

export function isFirstYouTubeResultRequest(text) {
  return getVisibleYouTubePosition(text) === 1;
}

// Only an explicit instruction to read the currently visible screen.
export function isScreenReadRequest(text) {
  const input = String(text || "").toLowerCase();
  return /স্ক্রিন|স্ক্রীন|screen|स्क्रीन|पर्दे/.test(input) && /পড়|পড়|read|पढ़/.test(input);
}
