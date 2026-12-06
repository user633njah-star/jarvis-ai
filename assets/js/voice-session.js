// Voice commands are collected until the user explicitly authorizes execution.
export function createVoiceSession() {
  let commands = [];
  return {
    accept(value) {
      let text = String(value || "").trim();
      if (!text) return { type: "empty" };
      // A wake phrase is recognized only during an explicitly started session.
      text = text.replace(/^(?:হে|হেই|এই|hey|hi)\s*(?:জারভিস|জার্ভিস|যারভিস|jarvis)[,।.!?\s]*/i, "").trim();
      if (!text) return { type: "ready" };
      const normalized = text.toLowerCase().replace(/[।.!?,]/g, " ").replace(/\s+/g, " ").trim();
      if (/^(বাতিল করো?|বাতিল|থামো|থামিয়ে দাও|cancel|stop)$/.test(normalized)) {
        commands = [];
        return { type: "cancel" };
      }
      if (/^(এখন )?(এই )?(কাজগুলো|কাজগুলি|কাজ গুলো|কাজটি|কাজটা|কাজ) (শুরু )?(করো|কর|করে দাও|শুরু করো|শুরু কর|চালু করো|চালু কর)$/.test(normalized) || /^(এখন শুরু করো|শুরু করো|execute|do it)$/.test(normalized)) {
        const pending = commands;
        commands = [];
        return { type: "execute", commands: pending };
      }
      if (/^(তুমি )?(কি|কী) করতে হবে (শোনো|শুনো)|^(শোনো|শুনো|আমি যা বলি শোনো)$/.test(normalized)) return { type: "ready" };
      commands.push(text);
      return { type: "queued", count: commands.length };
    },
    clear() { commands = []; },
  };
}

export function extractYouTubeQuery(input) {
  const words = String(input || "").trim().split(/\s+/);
  const fillers = /^(?:youtube|ইউটিউব|ইউটিউবে|ইউটিউবটা|অ্যাপ|অ্যাপটি|ওপেন|খোল|খোলো|খুলে|খুলুন|চালু|প্লে|বাজাও|শোনাও|খুঁজে|দেখাও|করুন|করো|করে|কর|দাও|দিন|দিয়ে|দিয়েই|তারপর|সার্চ|অনুসন্ধান|ও|এবং|স্ক্রিনে|থাকা|এখানে|ওই|থেকে|একটি|একটা|যেকোনো|প্রথম|কোনো|কোন|একখানা|এই|এটা|গান|গানটি|গানটা|ভিডিও|ভিডিওটি|ভিডিওটা|মিউজিক|song|music|video|play)$/i;
  return words.map((word) => word.replace(/^[,।:!?]+|[,।:!?]+$/g, ""))
    .filter((word) => word && !fillers.test(word)).join(" ");
}

// Deliberately limited to an explicit request for the first YouTube video.
export function isFirstYouTubeResultRequest(text) {
  const input = String(text || "").toLowerCase();
  return /প্রথম|ফার্স্ট|first/.test(input) && /গান|ভিডিও|video|song/.test(input) && /চালু|প্লে|play|বাজা|খোল/.test(input) && !extractYouTubeQuery(input);
}
