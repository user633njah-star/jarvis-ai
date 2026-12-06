// ============================================================================
// JARVIS / NOVA NEURAL BRAIN ENGINE (Autonomous Self-Learning Core)
// ============================================================================

const BRAIN_STORAGE_KEY = "jarvis_neural_brain_v1";

const DEFAULT_BRAIN = {
  assistantName: "নিও",
  ownerName: "বস",
  defaultCity: "Dhaka",
  xp: 20,
  totalInteractions: 0,
  voiceEnabled: true,
  recognitionLanguage: "bn-BD",
  provider: "auto", // auto | gemini | groq | pollinations
  geminiKey: "",
  groqKey: "",
  contacts: [
    { id: "c1", name: "আম্মু", phone: "" },
    { id: "c2", name: "আব্বু", phone: "" }
  ],
  memories: [
    { id: "m1", fact: "আমি আপনার নিজস্ব স্বয়ংসম্পূর্ণ এআই অ্যাসিস্ট্যান্ট জারভিস।", createdAt: Date.now() }
  ],
  customSkills: [
    {
      id: "s1",
      trigger: "সুপ্রভাত",
      response: "সুপ্রভাত বস! আশা করি আজকের দিনটি আপনার অসাধারণ কাটবে। আজ কী কী কাজ করতে হবে বলুন?",
      actionType: "none",
      actionPayload: ""
    }
  ],
  learnedMacros: [
    {
      id: "mac_demo_1",
      name: "আমার প্রিয় গান ম্যাক্রো",
      triggers: ["আগের মতো গান চালাও", "যেভাবে গান চালিয়েছিলাম সেভাবে চালাও"],
      steps: [
        { type: "open_app", label: "মিউজিক প্লেয়ার / YouTube ওপেন", target: "YouTube", url: "https://m.youtube.com" },
        { type: "search_play", label: "সার্চ করে গান চালু", query: "Bangla Lofi Song" }
      ],
      createdAt: Date.now()
    }
  ],
  wakeWordEnabled: false,
  floatingReactorEnabled: true,
  notes: []
};

export function loadBrain() {
  try {
    const raw = localStorage.getItem(BRAIN_STORAGE_KEY);
    if (!raw) return structuredClone(DEFAULT_BRAIN);
    const parsed = JSON.parse(raw);
    return {
      ...structuredClone(DEFAULT_BRAIN),
      ...parsed,
      assistantName: parsed.assistantName === "জারভিস" ? "নিও" : (parsed.assistantName || "নিও"),
      contacts: Array.isArray(parsed.contacts) ? parsed.contacts : structuredClone(DEFAULT_BRAIN.contacts),
      memories: Array.isArray(parsed.memories) ? parsed.memories : structuredClone(DEFAULT_BRAIN.memories),
      customSkills: Array.isArray(parsed.customSkills) ? parsed.customSkills : structuredClone(DEFAULT_BRAIN.customSkills),
      learnedMacros: Array.isArray(parsed.learnedMacros) ? parsed.learnedMacros : structuredClone(DEFAULT_BRAIN.learnedMacros),
      notes: Array.isArray(parsed.notes) ? parsed.notes : []
    };
  } catch {
    return structuredClone(DEFAULT_BRAIN);
  }
}

export function saveBrain(brain) {
  try {
    localStorage.setItem(BRAIN_STORAGE_KEY, JSON.stringify(brain));
  } catch (e) {
    console.warn("Brain storage warning:", e);
  }
}

export function addBrainXP(brain, points = 5) {
  brain.xp = (brain.xp || 0) + points;
  brain.totalInteractions = (brain.totalInteractions || 0) + 1;
  saveBrain(brain);
  return getBrainLevelInfo(brain.xp);
}

export function getBrainLevelInfo(xp = 0) {
  const level = Math.max(1, Math.floor(xp / 100) + 1);
  const currentLevelXp = xp % 100;
  let stageTitle = "নবজাতক নিউরাল কোর";
  if (level >= 2) stageTitle = "স্মার্ট লার্নিং ব্রেন";
  if (level >= 4) stageTitle = "অ্যাডভান্সড অটোনোমাস এআই";
  if (level >= 7) stageTitle = "জারভিস আল্ট্রা নিউরাল ইঞ্জিন";
  if (level >= 10) stageTitle = "সুপার ইন্টেলিজেন্ট কোর (Nova-X)";
  return { level, currentLevelXp, nextLevelXp: 100, stageTitle };
}

export function exportBrainJSON(brain) {
  // Backups may be shared; never include provider credentials.
  const { geminiKey, groqKey, ...safeBrain } = brain;
  return JSON.stringify(safeBrain, null, 2);
}

export function importBrainJSON(jsonText) {
  const parsed = JSON.parse(jsonText);
  if (!parsed || typeof parsed !== "object") {
    throw new Error("সঠিক ব্রেন ফাইল নয়");
  }
  const merged = {
    ...structuredClone(DEFAULT_BRAIN),
    ...parsed
  };
  saveBrain(merged);
  return merged;
}

// ----------------------------------------------------------------------------
// Bangla & English Number Normalization & Math Evaluator
// ----------------------------------------------------------------------------
const BN_DIGITS = { "০": "0", "১": "1", "২": "2", "৩": "3", "৪": "4", "৫": "5", "৬": "6", "৭": "7", "৮": "8", "৯": "9" };
const EN_TO_BN = ["০", "১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯"];

export function toEnglishDigits(str = "") {
  return String(str).replace(/[০-৯]/g, (d) => BN_DIGITS[d] ?? d);
}

export function toBanglaDigits(num) {
  return String(num).replace(/\d/g, (d) => EN_TO_BN[Number(d)] ?? d);
}

export function tryEvaluateMath(input) {
  let s = toEnglishDigits(input.toLowerCase());
  s = s
    .replace(/যোগ|প্লাস|\bplus\b/g, "+")
    .replace(/বিয়োগ|বিয়োগ|মাইনাস|\bminus\b/g, "-")
    .replace(/গুণ|গুন|\binto\b|\btimes\b|×/g, "*")
    .replace(/ভাগ|\bdivided by\b|÷/g, "/");

  const match = s.match(/(-?\d+(?:\.\d+)?(?:\s*[\+\-\*\/\%]\s*-?\d+(?:\.\d+)?)+)/);
  if (!match) return null;
  const expr = match[1].replace(/\s+/g, "");
  if (!/^[\d\.\+\-\*\/\%\(\)]+$/.test(expr)) return null;
  try {
    const fn = new Function(`return (${expr})`);
    const val = fn();
    if (typeof val === "number" && Number.isFinite(val)) {
      const rounded = Math.round(val * 10000) / 10000;
      return { expr, result: rounded, banglaResult: toBanglaDigits(rounded) };
    }
  } catch {
    return null;
  }
  return null;
}

// ----------------------------------------------------------------------------
// Autonomous Self-Learning Parser (Learns facts, names, skills from chat)
// ----------------------------------------------------------------------------
export function tryAutonomousLearning(text, brain) {
  const clean = text.trim();

  // 1. Owner Name Learning: "আমার নাম রহিম" / "my name is Rahim"
  const nameMatch =
    clean.match(/আমার নাম\s+([^\।\.\!\?]{2,30})/i) ||
    clean.match(/my name is\s+([^\.\!\?]{2,30})/i);
  if (nameMatch) {
    const newName = nameMatch[1].replace(/রাখো|মনে রেখো/g, "").trim();
    if (newName) {
      brain.ownerName = newName;
      brain.memories.unshift({
        id: "m_" + Date.now(),
        fact: `মালিকের নাম ${newName}`,
        createdAt: Date.now()
      });
      addBrainXP(brain, 20);
      return {
        learned: true,
        reply: `ঠিক আছে ${newName}! আমি আমার নিজস্ব ব্রেনে আপনার নাম স্থায়ীভাবে সেভ করে নিয়েছি। এখন থেকে আপনাকে "${newName}" বলে ডাকব।`
      };
    }
  }

  // 2. Assistant Rename: "তোমার নাম জার্ভিস রাখো" / "তোমার নাম নোভা"
  const botNameMatch = clean.match(/তোমার নাম\s+([^\।\.\!\?]{2,25}?)(?:\s+রাখো|\s+হবে|\s+দিলাম)?$/i);
  if (botNameMatch && !clean.includes("কী") && !clean.includes("কি")) {
    const botName = botNameMatch[1].trim();
    if (botName && botName.length <= 24) {
      brain.assistantName = botName;
      addBrainXP(brain, 20);
      return {
        learned: true,
        reply: `দারুণ! এখন থেকে আমার নাম "${botName}"। আমার নিউরাল কোরে নতুন নামটি আপডেট হয়ে গেছে।`
      };
    }
  }

  // 3. Teach Rule / Custom Trigger: "যখন আমি বলব X তখন বলবে Y"
  const ruleMatch =
    clean.match(/যখন(?:ই)?\s*(?:আমি\s*)?(?:বলব|বলবো)\s*["']?(.+?)["']?\s*তখন\s*(?:তুমি\s*)?(?:বলবে|উত্তর দিবে|বলবা)\s*["']?(.+?)["']?$/i) ||
    clean.match(/শিখে রাখো[:\s]+(.+?)\s*=\s*(.+)$/i);
  if (ruleMatch) {
    const trigger = ruleMatch[1].trim();
    const response = ruleMatch[2].trim();
    if (trigger && response) {
      brain.customSkills.unshift({
        id: "sk_" + Date.now(),
        trigger,
        response,
        actionType: "none",
        actionPayload: ""
      });
      addBrainXP(brain, 30);
      return {
        learned: true,
        reply: `নতুন কমান্ড শিখে নিয়েছি! এখন থেকে আপনি "${trigger}" বললেই আমি বলব: "${response}"। (+৩০ ব্রেন XP)`
      };
    }
  }

  // 4. Contact Saving via Voice/Text: "রহিমের নাম্বার 01712345678 সেভ করো"
  const contactMatch = toEnglishDigits(clean).match(/(.+?)(?:-এর| এর|র)?\s*(?:নাম্বার|নম্বর|ফোন|number)\s*(\+?\d{8,15})(?:\s*সেভ|\s*মনে রাখো)?/i);
  if (contactMatch && (clean.includes("সেভ") || clean.includes("মনে") || clean.includes("রাখো") || clean.includes("save"))) {
    const rawName = contactMatch[1].replace(/কন্টাক্টে|কন্টাক্ট|ফোনে/g, "").trim();
    const phone = contactMatch[2].trim();
    if (rawName && phone) {
      const existing = brain.contacts.find((c) => c.name.toLowerCase() === rawName.toLowerCase());
      if (existing) existing.phone = phone;
      else brain.contacts.unshift({ id: "c_" + Date.now(), name: rawName, phone });
      addBrainXP(brain, 25);
      return {
        learned: true,
        reply: `${rawName}-এর নাম্বার (${phone}) আমার ব্রেনে সেভ করে রেখেছি। এখন শুধু বলবেন "${rawName}-কে হোয়াটসঅ্যাপে মেসেজ দাও..." — আমি সরাসরি পাঠানোর ব্যবস্থা করে দেবো!`
      };
    }
  }

  // 5. Explicit Fact Memory: "মনে রেখো ..." / "মনে রাখবে ..." / "remember that ..."
  const memMatch =
    clean.match(/^(?:মনে রেখো|মনে রাখো|মনে রাখবে|ব্রেনে রাখো|সেভ করে রাখো)[,:\s]+(.+)$/i) ||
    clean.match(/^remember(?:\s+that)?[,:\s]+(.+)$/i);
  if (memMatch) {
    const fact = memMatch[1].trim();
    if (fact.length > 2) {
      brain.memories.unshift({
        id: "m_" + Date.now(),
        fact,
        createdAt: Date.now()
      });
      addBrainXP(brain, 20);
      return {
        learned: true,
        reply: `আমার মেমোরি কোরে স্থায়ীভাবে সংরক্ষণ করেছি: "${fact}"। ভবিষ‍্যতে যেকোনো সময় আমাকে এ বিষয়ে জিজ্ঞেস করতে পারেন!`
      };
    }
  }

  return { learned: false };
}

// ----------------------------------------------------------------------------
// Check Custom Learned Skills & Personal Memory Recall
// ----------------------------------------------------------------------------
export function matchLearnedSkillOrMemory(text, brain) {
  const lower = text.trim().toLowerCase();

  for (const sk of brain.customSkills) {
    if (!sk.trigger) continue;
    const trig = sk.trigger.toLowerCase();
    if (lower === trig || lower.includes(trig)) {
      return { type: "skill", skill: sk };
    }
  }

  if (
    lower.includes("আমার নাম কি") ||
    lower.includes("আমার নাম কী") ||
    lower.includes("আমি কে") ||
    lower.includes("what is my name")
  ) {
    return {
      type: "memory",
      reply:
        brain.ownerName && brain.ownerName !== "বস"
          ? `আপনার নাম ${brain.ownerName}! এটি আমার ব্রেনে সংরক্ষিত আছে।`
          : `আমি এখনো আপনাকে "বস" বলে ডাকি। আপনি "আমার নাম ..." বললে আমি আপনার আসল নাম শিখে নেব!`
    };
  }

  if (
    lower.includes("তোমার নাম কি") ||
    lower.includes("তোমার নাম কী") ||
    lower.includes("তুমি কে") ||
    lower.includes("পরিচয় দাও")
  ) {
    const lvl = getBrainLevelInfo(brain.xp);
    return {
      type: "memory",
      reply: `আমি ${brain.assistantName} — আপনার নিজস্ব স্বয়ংসম্পূর্ণ এআই অ্যাসিস্ট্যান্ট (লেভেল ${toBanglaDigits(lvl.level)}: ${lvl.stageTitle})। আমি আপনার প্রশ্নের উত্তর দিতে পারি, হোয়াটসঅ্যাপে মেসেজ পাঠাতে পারি, গান চালাতে পারি, আবহাওয়া জানাতে পারি এবং প্রতিদিন আপনার সাথে কথা বলে নতুন জিনিস শিখতে পারি!`
    };
  }

  // Search saved memories by keyword overlap
  if (lower.includes("কী মনে আছে") || lower.includes("কি মনে আছে") || lower.includes("মেমোরি দেখাও")) {
    const list = brain.memories.slice(0, 6).map((m, i) => `${toBanglaDigits(i + 1)}. ${m.fact}`).join("\n");
    return {
      type: "memory",
      reply: list ? `আমার ব্রেনে সংরক্ষিত সাম্প্রতিক তথ্য:\n${list}` : "আমার ব্রেনে এখনো কোনো ব্যক্তিগত নোট নেই। 'মনে রেখো ...' বলে আমাকে শেখাতে পারেন।"
    };
  }

  const words = lower.split(/\s+/).filter((w) => w.length >= 3);
  if (words.length > 0 && (lower.includes("কী") || lower.includes("কি") || lower.includes("কোথায়") || lower.includes("কবে"))) {
    for (const m of brain.memories) {
      const mf = m.fact.toLowerCase();
      const hits = words.filter((w) => !["আমার", "তোমার", "কি", "কী", "বলো", "জানো"].includes(w) && mf.includes(w));
      if (hits.length >= 2) {
        return {
          type: "memory",
          reply: `আমার মেমোরি ব্রেন বলছে: "${m.fact}"`
        };
      }
    }
  }

  return null;
}

// ----------------------------------------------------------------------------
// Live Weather Engine (Open-Meteo Free API - No API Key Needed)
// ----------------------------------------------------------------------------
const BD_CITY_MAP = {
  "ঢাকা": "Dhaka",
  "চট্টগ্রাম": "Chittagong",
  "চিটাগাং": "Chittagong",
  "সিলেট": "Sylhet",
  "রাজশাহী": "Rajshahi",
  "খুলনা": "Khulna",
  "বরিশাল": "Barisal",
  "রংপুর": "Rangpur",
  "ময়মনসিংহ": "Mymensingh",
  "কুমিল্লা": "Comilla",
  "গাজীপুর": "Gazipur",
  "নারায়ণগঞ্জ": "Narayanganj",
  "বগুড়া": "Bogra",
  "কক্সবাজার": "Cox's Bazar",
  "যশোর": "Jessore",
  "দিনাজপুর": "Dinajpur",
  "কলকাতা": "Kolkata"
};

const WEATHER_CODES_BN = {
  0: "পরিষ্কার আকাশ ☀️",
  1: "প্রায় পরিষ্কার আকাশ 🌤️",
  2: "আংশিক মেঘলা ⛅",
  3: "মেঘলা আকাশ ☁️",
  45: "কুয়াশাচ্ছন্ন 🌫️",
  48: "ঘন কুয়াশা 🌫️",
  51: "হালকা গুঁড়ি গুঁড়ি বৃষ্টি 🌦️",
  53: "মাঝারি গুঁড়ি বৃষ্টি 🌦️",
  55: "ঘন গুঁড়ি বৃষ্টি 🌧️",
  61: "হালকা বৃষ্টি 🌧️",
  63: "মাঝারি বৃষ্টি 🌧️",
  65: "ভারী বৃষ্টি ⛈️",
  80: "হালকা দমকা বৃষ্টি 🌦️",
  81: "মাঝারি ঝড়ো বৃষ্টি 🌧️",
  82: "তীব্র বর্ষণ ⛈️",
  95: "বজ্রসহ ঝড়বৃষ্টি ⛈️"
};

export function extractCityFromWeatherQuery(text, fallbackCity = "Dhaka") {
  for (const [bn, en] of Object.entries(BD_CITY_MAP)) {
    if (text.includes(bn)) return { label: bn, query: en };
  }
  const enMatch = text.match(/(?:in|at|of)\s+([a-zA-Z\s]{3,24})/i);
  if (enMatch) {
    const c = enMatch[1].replace(/weather|today|now/gi, "").trim();
    if (c) return { label: c, query: c };
  }
  return { label: fallbackCity === "Dhaka" ? "ঢাকা" : fallbackCity, query: fallbackCity || "Dhaka" };
}

export async function fetchLiveWeather(text, brain) {
  const { label, query } = extractCityFromWeatherQuery(text, brain.defaultCity);

  let lat = 23.8103;
  let lon = 90.4125;
  let resolvedName = label;

  try {
    const geoRes = await fetch(
      `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(query)}&count=1&language=en&format=json`
    );
    if (geoRes.ok) {
      const geoData = await geoRes.json();
      if (geoData.results && geoData.results.length > 0) {
        lat = geoData.results[0].latitude;
        lon = geoData.results[0].longitude;
        resolvedName = label || geoData.results[0].name;
      }
    }
  } catch {
    // Fallback to Dhaka coordinates
  }

  const wRes = await fetch(
    `https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto`
  );
  if (!wRes.ok) throw new Error("আবহাওয়া সার্ভারের সাথে সংযোগ করা যায়নি");
  const data = await wRes.json();
  const cur = data.current || {};
  const daily = data.daily || {};

  const temp = Math.round(cur.temperature_2m ?? 29);
  const feels = Math.round(cur.apparent_temperature ?? temp);
  const humidity = Math.round(cur.relative_humidity_2m ?? 65);
  const wind = Math.round(cur.wind_speed_10m ?? 8);
  const condition = WEATHER_CODES_BN[cur.weather_code] || "স্বাভাবিক আবহাওয়া 🌤️";
  const maxT = daily.temperature_2m_max ? Math.round(daily.temperature_2m_max[0]) : temp + 2;
  const minT = daily.temperature_2m_min ? Math.round(daily.temperature_2m_min[0]) : temp - 3;
  const rainProb = daily.precipitation_probability_max ? daily.precipitation_probability_max[0] : 0;

  const speechText = `${resolvedName}-এর আজকের আবহাওয়া ${condition.replace(/[^\u0980-\u09FF\s]/g, "")}। বর্তমান তাপমাত্রা ${toBanglaDigits(temp)} ডিগ্রি সেলসিয়াস, যা অনুভূত হচ্ছে ${toBanglaDigits(feels)} ডিগ্রির মতো। বাতাসে আর্দ্রতা শতকরা ${toBanglaDigits(humidity)} ভাগ এবং বৃষ্টির সম্ভাবনা শতকরা ${toBanglaDigits(rainProb)} ভাগ।`;

  return {
    city: resolvedName,
    temp,
    feels,
    humidity,
    wind,
    condition,
    maxT,
    minT,
    rainProb,
    speechText
  };
}

// ----------------------------------------------------------------------------
// Song / Music / YouTube Search Engine
// ----------------------------------------------------------------------------
export async function searchPlayableMusic(songQuery) {
  const cleanQuery = String(songQuery || "").trim();
  if (!cleanQuery) throw new Error("A search query is required");

  // Try Piped public API to get a direct embeddable YouTube videoId without API key
  const pipedInstances = [
    "https://pipedapi.kavin.rocks",
    "https://pipedapi.tokhmi.xyz"
  ];

  for (const host of pipedInstances) {
    try {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 3200);
      const res = await fetch(`${host}/search?q=${encodeURIComponent(cleanQuery)}&filter=videos`, {
        signal: controller.signal
      });
      clearTimeout(timer);
      if (res.ok) {
        const data = await res.json();
        const first = (data.items || []).find((item) => item.url && item.url.includes("v="));
        if (first) {
          const vidMatch = first.url.match(/v=([a-zA-Z0-9_-]{11})/);
          if (vidMatch) {
            return {
              query: cleanQuery,
              title: first.title || cleanQuery,
              videoId: vidMatch[1],
              ytUrl: `https://www.youtube.com/watch?v=${vidMatch[1]}`
            };
          }
        }
      }
    } catch {
      // Try next fallback
    }
  }

  return {
    query: cleanQuery,
    title: cleanQuery,
    videoId: null,
    ytUrl: `https://www.youtube.com/results?search_query=${encodeURIComponent(cleanQuery)}`
  };
}

// ----------------------------------------------------------------------------
// Wikipedia + AI Cloud / Neural Answer Engine (Works WITHOUT API Key + Optional Keys)
// ----------------------------------------------------------------------------
async function searchWikipediaSummary(query, lang = "bn") {
  try {
    const searchUrl = `https://${lang}.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(query)}&utf8=&format=json&origin=*`;
    const sRes = await fetch(searchUrl);
    if (!sRes.ok) return null;
    const sData = await sRes.json();
    const top = sData?.query?.search?.[0];
    if (!top) return null;

    const sumUrl = `https://${lang}.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(top.title)}`;
    const pRes = await fetch(sumUrl);
    if (!pRes.ok) return null;
    const pData = await pRes.json();
    if (pData?.extract) {
      return {
        title: pData.title,
        extract: pData.extract,
        pageUrl: pData?.content_urls?.desktop?.page || `https://${lang}.wikipedia.org/wiki/${encodeURIComponent(top.title)}`
      };
    }
  } catch {
    return null;
  }
  return null;
}

export async function askSmartAI(userPrompt, brain, conversationHistory = []) {
  const memorySummary = brain.memories.slice(0, 8).map((m) => `- ${m.fact}`).join("\n");
  const systemPrompt = `তুমি "${brain.assistantName}", ব্যবহারকারী "${brain.ownerName}"-এর নিজস্ব বুদ্ধিমান বাংলা পার্সোনাল এআই অ্যাসিস্ট্যান্ট (Jarvis-এর মতো)। ব্যবহারকারী যে ভাষায় বলবে, সেই ভাষায় আন্তরিক ও সংক্ষিপ্তভাবে উত্তর দেবে।
ব্যবহারকারী সম্পর্কে তোমার ব্রেনে থাকা তথ্য:
${memorySummary || "এখনো বিশেষ তথ্য নেই।"}`;

  // Explicitly choosing Gemini never silently sends the prompt elsewhere.
  if (brain.provider === "gemini" && !brain.geminiKey) {
    return { text: "Gemini চালাতে অ্যাপের সেটিংসে আপনার নিজস্ব API key দিন। কী কারও সঙ্গে শেয়ার করবেন না।", source: "Gemini AI" };
  }
  if (brain.geminiKey && (brain.provider === "auto" || brain.provider === "gemini")) {
    try {
      const res = await fetch(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
        {
          method: "POST",
          headers: { "Content-Type": "application/json", "x-goog-api-key": brain.geminiKey },
          signal: AbortSignal.timeout(20000),
          body: JSON.stringify({
            contents: [{ role: "user", parts: [{ text: `${systemPrompt}\n\nপ্রশ্ন: ${userPrompt}` }] }]
          })
        }
      );
      if (res.ok) {
        const data = await res.json();
        const txt = data?.candidates?.[0]?.content?.parts?.[0]?.text;
        if (txt) return { text: txt.trim(), source: "Gemini AI" };
      }
    } catch {
      // Show a provider-specific error instead of forwarding the prompt elsewhere.
    }
    return { text: "Gemini থেকে উত্তর পাওয়া যায়নি। ইন্টারনেট, API key ও Gemini অ্যাক্সেস পরীক্ষা করুন।", source: "Gemini AI" };
  }

  // 2. Optional Groq API if user provided key
  if (brain.groqKey && (brain.provider === "auto" || brain.provider === "groq")) {
    try {
      const res = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${brain.groqKey}`
        },
        body: JSON.stringify({
          model: "llama-3.3-70b-versatile",
          messages: [
            { role: "system", content: systemPrompt },
            ...conversationHistory.slice(-4),
            { role: "user", content: userPrompt }
          ],
          temperature: 0.6
        })
      });
      if (res.ok) {
        const data = await res.json();
        const txt = data?.choices?.[0]?.message?.content;
        if (txt) return { text: txt.trim(), source: "Groq Llama-3.3" };
      }
    } catch {
      // Fallback below
    }
  }

  // 3. Zero-Key Free AI Engine (Pollinations OpenAI-compatible text endpoint)
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 8500);
    const res = await fetch("https://text.pollinations.ai/openai", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      signal: controller.signal,
      body: JSON.stringify({
        model: "openai",
        messages: [
          { role: "system", content: systemPrompt },
          ...conversationHistory.slice(-4),
          { role: "user", content: userPrompt }
        ]
      })
    });
    clearTimeout(timer);
    if (res.ok) {
      const data = await res.json();
      const txt = data?.choices?.[0]?.message?.content;
      if (txt && txt.trim()) {
        return { text: txt.trim(), source: `${brain.assistantName} ক্লাউড ব্রেন` };
      }
    }
  } catch {
    // Fallback to Wikipedia + Built-in Knowledge
  }

  // 4. Live Wikipedia Search (Bangla first, then English)
  const cleanWikiQ = userPrompt
    .replace(/সম্পর্কে বলো|সম্পর্কে জানাও|কাকে বলে|কী|কি|কে ছিলেন|কে|বলো|জানাও|\?/g, "")
    .trim();
  if (cleanWikiQ.length >= 2) {
    const bnWiki = await searchWikipediaSummary(cleanWikiQ, "bn");
    if (bnWiki) {
      return {
        text: `${bnWiki.extract}`,
        source: `উইকিপিডিয়া (${bnWiki.title})`,
        link: bnWiki.pageUrl
      };
    }
    const enWiki = await searchWikipediaSummary(cleanWikiQ, "en");
    if (enWiki) {
      return {
        text: `নেট থেকে পাওয়া তথ্য (${enWiki.title}):\n${enWiki.extract}`,
        source: `Wikipedia (${enWiki.title})`,
        link: enWiki.pageUrl
      };
    }
  }

  // 5. Offline Resilient Autonomous Reply
  return {
    text: `বস (${brain.ownerName}), আমি আপনার কথাটি বুঝতে পেরেছি। বর্তমানে ফ্রি ক্লাউড নেটওয়ার্কে ধীরগতি থাকায় আমার লোকাল ব্রেন থেকে উত্তর দিচ্ছি। আপনি চাইলে আমাকে "যখন আমি বলব ... তখন বলবে ..." বলে নতুন উত্তর শিখিয়ে দিতে পারেন অথবা সেটিংস থেকে ফ্রি Gemini API Key যুক্ত করলে আমি যেকোনো জটিল প্রশ্নের গভীর উত্তর দিতে পারব!`,
    source: `${brain.assistantName} লোকাল নিউরাল কোর`
  };
}

// ----------------------------------------------------------------------------
// Screen Action & Workflow Learning Engine (Watch & Replay Brain)
// ----------------------------------------------------------------------------
export function matchLearnedMacro(text, brain) {
  const lower = text.trim().toLowerCase();
  if (!Array.isArray(brain.learnedMacros) || brain.learnedMacros.length === 0) return null;

  // Check explicit trigger match
  for (const mac of brain.learnedMacros) {
    const triggers = Array.isArray(mac.triggers) ? mac.triggers : [];
    for (const trig of triggers) {
      if (trig && lower.includes(trig.toLowerCase())) {
        return { macro: mac, overrideQuery: extractSongOverride(text, trig) };
      }
    }
    if (mac.name && lower.includes(mac.name.toLowerCase())) {
      return { macro: mac, overrideQuery: extractSongOverride(text, mac.name) };
    }
  }

  // Natural Bangla "Do it the way I searched / played before" phrasing
  const asksReplay =
    (lower.includes("যেভাবে") || lower.includes("যেরকম") || lower.includes("আগের মত") || lower.includes("আগের মতো") || lower.includes("শিখিয়েছিলাম") || lower.includes("দেখিয়েছিলাম")) &&
    (lower.includes("গান") || lower.includes("সার্চ") || lower.includes("চাষ") || lower.includes("চালু") || lower.includes("ওপেন") || lower.includes("করেছিলাম"));

  if (asksReplay) {
    const latestMacro = brain.learnedMacros[0];
    return { macro: latestMacro, overrideQuery: extractSongOverride(text, "") };
  }

  return null;
}

function extractSongOverride(fullText, matchedTrigger = "") {
  let cleaned = fullText;
  if (matchedTrigger) {
    cleaned = cleaned.replace(new RegExp(matchedTrigger, "gi"), "");
  }
  cleaned = cleaned
    .replace(
      /আমি যেভাবে|যেভাবে|যেরকম ভাবে|যেরকম|ওরকম ভাবে|সেভাবে|আগের মতো|আগের মত|সার্চ করছি|সার্চ করেছিলাম|চাষ করছি|গান চালু করছি|গানটা চালু করো|গান চালু করো|এটুকু ওপেন করে|ওপেন করে|নিজের ব্রেন দিয়ে|জ্ঞান অনুযায়ী|আবার|করো|কর/gi,
      ""
    )
    .trim();
  return cleaned.length >= 3 ? cleaned : "";
}

export function saveWatchedMacro(brain, { name, triggers, steps }) {
  if (!Array.isArray(brain.learnedMacros)) brain.learnedMacros = [];
  const macro = {
    id: "mac_" + Date.now(),
    name: name || `শেখা অ্যাকশন #${brain.learnedMacros.length + 1}`,
    triggers: Array.isArray(triggers) && triggers.length > 0 ? triggers : [name],
    steps: Array.isArray(steps) ? steps : [],
    createdAt: Date.now()
  };
  brain.learnedMacros.unshift(macro);
  addBrainXP(brain, 40);
  return macro;
}

