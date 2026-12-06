// Voice sessions last only while the user has enabled listening. Simple YouTube
// controls can run immediately; other actions still require confirmation.
function isDirectMediaRequest(text) {
  const input = text.toLowerCase();
  if (/হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|whatsapp|মেসেজ|বার্তা|কল|ফোন|টাকা|পেমেন্ট|ডিলিট|মুছ|send|message|call|delete|pay/i.test(input)) return false;
  const youtube = /ইউটিউব|youtube/i.test(input);
  const mediaAction = /গান|ভিডিও|মিউজিক|song|video|music/i.test(input) && /চালু|চালাও|লাগাও|প্লে|play|বাজা|খোল/i.test(input);
  return youtube || mediaAction;
}

export function createVoiceSession() {
  let commands = [];
  let planning = false;
  let armed = true; // The initial tap authorizes the next instruction.
  return {
    accept(value) {
      let text = String(value || "").trim();
      if (!text) return { type: "empty" };
      const wake = /^(?:হে|হেই|এই|hey|hi)\s*(?:জারভিস|জার্ভিস|যারভিস|jarvis)[,।.!?\s]*/i;
      const hadWake = wake.test(text);
      if (hadWake) {
        text = text.replace(wake, "").trim();
        armed = true;
        if (!text) return { type: "wake" };
      }
      const normalized = text.toLowerCase().replace(/[।.!?,]/g, " ").replace(/\s+/g, " ").trim();
      if (/^(বাতিল করো?|বাতিল|থামো|থামিয়ে দাও|cancel|stop)$/.test(normalized)) {
        commands = []; planning = false; armed = true;
        return { type: "cancel" };
      }
      if (/^(এখন )?(এই )?(কাজগুলো|কাজগুলি|কাজ গুলো|কাজটি|কাজটা|কাজ) (শুরু )?(করো|কর|করে দাও|শুরু করো|শুরু কর|চালু করো|চালু কর)$/.test(normalized) || /^(এখন শুরু করো|শুরু করো|execute|do it)$/.test(normalized)) {
        const pending = commands;
        commands = []; planning = false; armed = false;
        return { type: "execute", commands: pending };
      }
      if (/^(তুমি )?(কি|কী) করতে হবে (শোনো|শুনো)|^(শোনো|শুনো|আমি যা বলি শোনো)$/.test(normalized)) {
        planning = true; armed = true;
        return { type: "ready" };
      }
      // After an action, ignore ambient speech until another wake phrase.
      if (!armed && !planning) return { type: "ignored" };
      if (!planning && isDirectMediaRequest(text)) {
        armed = false;
        return { type: "execute", commands: [text] };
      }
      commands.push(text);
      planning = true;
      return { type: "queued", count: commands.length };
    },
    clear() { commands = []; planning = false; armed = true; },
  };
}

export function extractYouTubeQuery(input) {
  const words = String(input || "").trim().split(/\s+/);
  const fillers = /^(?:youtube|ইউটিউব|ইউটিউবে|ইউটিউবটা|অ্যাপ|অ্যাপটি|ওপেন|খোল|খোলো|খুলে|খুলুন|চালু|চালাও|লাগাও|লাগিয়ে|লাগিয়ে|প্লে|বাজাও|শোনাও|খুঁজে|দেখাও|করুন|করো|করে|কর|দাও|দিন|দিয়ে|দিয়েই|তারপর|সার্চ|অনুসন্ধান|ও|এবং|স্ক্রিনে|থাকা|এখানে|ওই|থেকে|একটি|একটা|যেকোনো|প্রথম|কোনো|কোন|একখানা|এই|এটা|গান|গানটি|গানটা|ভিডিও|ভিডিওটি|ভিডিওটা|মিউজিক|song|music|video|play)$/i;
  return words.map((word) => word.replace(/^[,।:!?]+|[,।:!?]+$/g, ""))
    .filter((word) => word && !fillers.test(word)).join(" ");
}

// Deliberately limited to an explicit request for the first YouTube video.
export function isFirstYouTubeResultRequest(text) {
  const input = String(text || "").toLowerCase();
  return /প্রথম|ফার্স্ট|first/.test(input) && /গান|ভিডিও|video|song/.test(input) && /চালু|প্লে|play|বাজা|খোল/.test(input) && !extractYouTubeQuery(input);
}
