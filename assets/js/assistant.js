import {
  loadBrain,
  saveBrain,
  addBrainXP,
  getBrainLevelInfo,
  exportBrainJSON,
  importBrainJSON,
  toEnglishDigits,
  toBanglaDigits,
  tryEvaluateMath,
  tryAutonomousLearning,
  matchLearnedSkillOrMemory,
  matchLearnedMacro,
  saveWatchedMacro,
  fetchLiveWeather,
  searchPlayableMusic,
  askSmartAI
} from "./assistant-brain.js";
import { createVoiceSession, extractYouTubeQuery, getVisibleYouTubePosition, getScreenReadMode, parseScreenScroll, parseScreenButtonClick, parseSystemNavigation, parseMessengerNavigation, parseSocialAppLaunch, hasUnresolvedVideoOrdinal, parseFacebookSection } from "./voice-session.js";

// ============================================================================
// MAIN ASSISTANT CONTROLLER (Voice + Actions + Native Android Bridge + UI)
// ============================================================================

let brain = loadBrain();
const chatHistory = [];
let recognition = null;
let isListening = false;
let deferredInstallPrompt = null;
const voiceSession = createVoiceSession({ continuous: true });
let lastYouTubeQuery = "";

// Screen Action Watching State
let isWatchingScreen = false;
let currentWatchedSteps = [];
let hudTimer = null;

// Native Android Bridge check (when running inside the built Android APK!)
function hasAndroidBridge() {
  return typeof window.JarvisAndroid !== "undefined" && window.JarvisAndroid !== null;
}

// App Directory Map (Web + Android Intent / Package targets)
const APP_TARGETS = [
  {
    keywords: ["whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ", "হোয়াটস আপ"],
    name: "WhatsApp",
    webUrl: "https://wa.me/",
    pkg: "com.whatsapp",
    icon: "💬"
  },
  {
    keywords: ["youtube", "ইউটিউব", "ইউটিউবে", "यूट्यूब"],
    name: "YouTube",
    webUrl: "https://m.youtube.com",
    pkg: "com.google.android.youtube",
    icon: "▶️"
  },
  {
    keywords: ["facebook", "ফেসবুক", "ফেইসবুক"],
    name: "Facebook",
    webUrl: "https://m.facebook.com",
    pkg: "com.facebook.katana",
    icon: "📘"
  },
  {
    keywords: ["messenger", "মেসেঞ্জার"],
    name: "Messenger",
    webUrl: "https://www.messenger.com",
    pkg: "com.facebook.orca",
    icon: "⚡"
  },
  {
    keywords: ["mx player", "mx প্লেয়ার", "এমএক্স প্লেয়ার", "ম্যাক্স প্লেয়ার"],
    name: "MX Player",
    webUrl: "https://play.google.com/store/apps/details?id=com.mxtech.videoplayer.ad",
    pkg: "com.mxtech.videoplayer.ad",
    icon: "🎞️"
  },
  {
    keywords: ["chrome", "ব্রাউজার", "গুগল", "google"],
    name: "Google",
    webUrl: "https://www.google.com",
    pkg: "com.android.chrome",
    icon: "🌐"
  },
  {
    keywords: ["map", "maps", "ম্যাপ", "লোকেশন"],
    name: "Google Maps",
    webUrl: "https://maps.google.com",
    pkg: "com.google.android.apps.maps",
    icon: "🗺️"
  }
];

// DOM References
const els = {
  assistantTitle: document.getElementById("assistantTitle"),
  levelBadge: document.getElementById("levelBadge"),
  stageSub: document.getElementById("stageSub"),
  reactor: document.getElementById("arcReactor"),
  reactorIcon: document.getElementById("reactorIcon"),
  reactorStatus: document.getElementById("reactorStatus"),
  chatStream: document.getElementById("chatStream"),
  userInput: document.getElementById("userInput"),
  micBtn: document.getElementById("micBtn"),
  sendBtn: document.getElementById("sendBtn"),
  voiceToggleBtn: document.getElementById("voiceToggleBtn"),
  wakeWordBtn: document.getElementById("wakeWordBtn"),
  installPwaBtn: document.getElementById("installPwaBtn"),
  // Floating Draggable Reactor Elements
  floatingReactor: document.getElementById("floatingReactor"),
  floatingBob: document.getElementById("floatingBob"),
  floatingCoreIcon: document.getElementById("floatingCoreIcon"),
  floatingHud: document.getElementById("floatingHud"),
  // Watch & Learn Elements
  watchBanner: document.getElementById("watchBanner"),
  watchStepCount: document.getElementById("watchStepCount"),
  finishWatchBtn: document.getElementById("finishWatchBtn"),
  startWatchBtn: document.getElementById("startWatchBtn"),
  stopWatchBtn: document.getElementById("stopWatchBtn"),
  demoSearchInput: document.getElementById("demoSearchInput"),
  demoSearchPlayBtn: document.getElementById("demoSearchPlayBtn"),
  demoRecordedSteps: document.getElementById("demoRecordedSteps"),
  macroList: document.getElementById("macroList"),
  launchSystemOverlayBtn: document.getElementById("launchSystemOverlayBtn"),
  // Brain Tab Elements
  xpFill: document.getElementById("xpFill"),
  xpText: document.getElementById("xpText"),
  statLevel: document.getElementById("statLevel"),
  statMemories: document.getElementById("statMemories"),
  statSkills: document.getElementById("statSkills"),
  memoryInput: document.getElementById("memoryInput"),
  addMemoryBtn: document.getElementById("addMemoryBtn"),
  memoryList: document.getElementById("memoryList"),
  skillTrigger: document.getElementById("skillTrigger"),
  skillResponse: document.getElementById("skillResponse"),
  addSkillBtn: document.getElementById("addSkillBtn"),
  skillList: document.getElementById("skillList"),
  contactName: document.getElementById("contactName"),
  contactPhone: document.getElementById("contactPhone"),
  addContactBtn: document.getElementById("addContactBtn"),
  contactList: document.getElementById("contactList"),
  exportBrainBtn: document.getElementById("exportBrainBtn"),
  importBrainInput: document.getElementById("importBrainInput"),
  // Settings Tab Elements
  cfgAssistantName: document.getElementById("cfgAssistantName"),
  cfgOwnerName: document.getElementById("cfgOwnerName"),
  cfgCity: document.getElementById("cfgCity"),
  cfgRecognitionLanguage: document.getElementById("cfgRecognitionLanguage"),
  cfgProvider: document.getElementById("cfgProvider"),
  cfgGeminiKey: document.getElementById("cfgGeminiKey"),
  cfgGroqKey: document.getElementById("cfgGroqKey"),
  saveSettingsBtn: document.getElementById("saveSettingsBtn")
};

// ----------------------------------------------------------------------------
// Speech Synthesis (Bangla Voice Output)
// ----------------------------------------------------------------------------
function showFloatingHud(msg, durationMs = 4200) {
  if (!els.floatingHud) return;
  els.floatingHud.textContent = msg;
  els.floatingHud.classList.add("visible");
  clearTimeout(hudTimer);
  if (durationMs > 0) {
    hudTimer = setTimeout(() => {
      els.floatingHud?.classList.remove("visible");
    }, durationMs);
  }
}

function setReactorMode(mode, statusText) {
  els.reactor?.classList.remove("listening", "speaking", "thinking");
  els.floatingReactor?.classList.remove("listening", "watching");

  if (mode !== "idle") els.reactor?.classList.add(mode);
  if (mode === "listening") {
    if (els.reactorIcon) els.reactorIcon.textContent = "🎙️";
    if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = "🎙️";
    els.floatingReactor?.classList.add("listening");
    showFloatingHud("🎙️ শুনছি বস... বলুন!", 0);
  } else if (mode === "speaking") {
    if (els.reactorIcon) els.reactorIcon.textContent = "🔊";
    if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = "🔊";
    showFloatingHud(`🔊 ${statusText || "বলছি..."}`, 4000);
  } else if (mode === "thinking") {
    if (els.reactorIcon) els.reactorIcon.textContent = "🧠";
    if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = "🧠";
    showFloatingHud("🧠 ব্রেন প্রসেস করছে...", 3500);
  } else {
    if (els.reactorIcon) els.reactorIcon.textContent = "⚡";
    if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = isWatchingScreen ? "👁️" : "⚡";
    if (isWatchingScreen) els.floatingReactor?.classList.add("watching");
  }

  if (statusText && els.reactorStatus) els.reactorStatus.textContent = statusText;
}

export function speakBangla(text) {
  if (!brain.voiceEnabled) return;
  const cleanSpeech = String(text)
    .replace(/https?:\/\/\S+/g, "")
    .replace(/[*#_`~]/g, "")
    .trim();
  if (!cleanSpeech) return;

  // Use Native Android TTS if inside APK
  if (hasAndroidBridge() && typeof window.JarvisAndroid.speak === "function") {
    try {
      setReactorMode("speaking", `${brain.assistantName} কথা বলছে...`);
      window.JarvisAndroid.speak(cleanSpeech);
      setTimeout(() => setReactorMode("idle", "কথা বলতে মাইকে ট্যাপ করুন"), Math.min(8000, cleanSpeech.length * 75));
      return;
    } catch {
      // Fallback to Web Speech
    }
  }

  if (!("speechSynthesis" in window)) return;
  try {
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(cleanSpeech);
    const voices = window.speechSynthesis.getVoices();
    const bnVoice =
      voices.find((v) => v.lang && v.lang.toLowerCase().startsWith("bn")) ||
      voices.find((v) => v.name && v.name.toLowerCase().includes("bangla")) ||
      voices.find((v) => v.lang && v.lang.toLowerCase().includes("hi"));
    if (bnVoice) utter.voice = bnVoice;
    utter.lang = bnVoice?.lang || "bn-BD";
    utter.rate = 1.0;
    utter.pitch = 1.02;

    utter.onstart = () => setReactorMode("speaking", `${brain.assistantName} কথা বলছে...`);
    utter.onend = () => setReactorMode("idle", "আমি প্রস্তুত — মাইকে ট্যাপ করে বলুন");
    utter.onerror = () => setReactorMode("idle", "আমি প্রস্তুত — মাইকে ট্যাপ করে বলুন");

    window.speechSynthesis.speak(utter);
  } catch {
    setReactorMode("idle", "আমি প্রস্তুত");
  }
}

// ----------------------------------------------------------------------------
// Speech Recognition (Bangla Voice Input)
// ----------------------------------------------------------------------------
function initSpeechRecognition() {
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SR) return null;

  const rec = new SR();
  rec.lang = brain.recognitionLanguage || "bn-BD";
  rec.interimResults = true;
  rec.continuous = false;

  rec.onstart = () => {
    isListening = true;
    els.micBtn.classList.add("listening");
    setReactorMode("listening", "শুনছি... বলুন বস!");
  };

  rec.onresult = (event) => {
    let transcript = "";
    for (let i = event.resultIndex; i < event.results.length; i++) {
      transcript += event.results[i][0].transcript;
    }
    els.userInput.value = transcript;
    els.reactorStatus.textContent = `শুনছি: "${transcript}"`;
    showFloatingHud(`🎙️ "${transcript}"`, 3000);
    if (event.results[event.results.length - 1].isFinal) {
      let finalCmd = transcript.trim();
      if (!finalCmd) return;

      // Wake-word mode check: e.g. "হে জারভিস ...", "হেই জারভিস ...", "জারভিস ..."
      const botLower = (brain.assistantName || "জারভিস").toLowerCase();
      const lowerCmd = finalCmd.toLowerCase();
      if (brain.wakeWordEnabled) {
        const wakeHit =
          lowerCmd.includes(botLower) ||
          lowerCmd.includes("jarvis") ||
          lowerCmd.includes("জারভিস") ||
          lowerCmd.includes("যারভিস") ||
          lowerCmd.includes("হেই") ||
          lowerCmd.includes("এই যে");
        if (wakeHit) {
          finalCmd = finalCmd
            .replace(new RegExp(`হে\\s*${brain.assistantName}|হেই\\s*${brain.assistantName}|${brain.assistantName}|hey\\s*jarvis|jarvis|হে\\s*জারভিস|জারভিস|যারভিস`, "gi"), "")
            .trim();
          if (!finalCmd) {
            speakBangla(`জি ${brain.ownerName}, আমি শুনছি! কী করতে হবে বলুন?`);
            showFloatingHud(`⚡ জি ${brain.ownerName}, বলুন!`, 4000);
            return;
          }
          handleUserCommand(finalCmd);
        }
      } else {
        handleUserCommand(finalCmd);
      }
    }
  };

  rec.onerror = (e) => {
    isListening = false;
    els.micBtn.classList.remove("listening");
    if (e.error === "not-allowed") {
      brain.wakeWordEnabled = false;
      saveBrain(brain);
      refreshBrainUI();
      setReactorMode("idle", "মাইক্রোফোন পারমিশন দিন (ব্রাউজারের অ্যাড্রেস বার থেকে Allow করুন)");
    } else if (!brain.wakeWordEnabled) {
      setReactorMode("idle", "আবার বলার জন্য রিয়্যাক্টর বা মাইকে ট্যাপ করুন");
    }
  };

  rec.onend = () => {
    isListening = false;
    els.micBtn.classList.remove("listening");
    if (brain.wakeWordEnabled) {
      setTimeout(() => {
        if (brain.wakeWordEnabled && !isListening) {
          try { rec.start(); } catch {}
        }
      }, 450);
    } else if (!els.reactor.classList.contains("thinking") && !els.reactor.classList.contains("speaking")) {
      setReactorMode("idle", "কথা বলতে ভাসমান রিয়্যাক্টর বা মাইকে ট্যাপ করুন");
    }
  };

  return rec;
}

function toggleVoiceListening() {
  if (hasAndroidBridge() && typeof window.JarvisAndroid.startVoiceRecognition === "function") {
    window.JarvisAndroid.startVoiceRecognition();
    return;
  }
  if (!recognition) {
    recognition = initSpeechRecognition();
  }
  if (!recognition) {
    appendBotMessage(
      "আপনার বর্তমান ব্রাউজারে সরাসরি ভয়েস ইনপুট সাপোর্ট করছে না। ফোনের **Google Chrome** ব্রাউজার অথবা আমাদের **Android APK** ব্যবহার করলে বাংলা ভয়েস একদম নিখুঁত কাজ করবে! নিচে লিখে কমান্ড দিতে পারেন।"
    );
    return;
  }
  if (isListening) {
    recognition.stop();
  } else {
    try {
      window.speechSynthesis?.cancel();
      recognition.start();
    } catch {
      recognition.stop();
    }
  }
}

// Each turn is serialized. Native recognition resumes after command processing and TTS.
let phoneSessionGeneration = 0;
window.onAndroidVoiceResult = async function (spokenText) {
  const generation = phoneSessionGeneration;
  const current = () => generation === phoneSessionGeneration;
  try {
    const result = voiceSession.accept(spokenText);
    if (["wake", "ready", "execute"].includes(result.type)) {
      window.JarvisAndroid?.showCommandTranscript(spokenText);
    }
    if (result.type === "wake") {
      showFloatingHud("জি স্যার, বলুন", 3000);
      window.JarvisAndroid?.acknowledgeWake();
    } else if (result.type === "ready") {
      showFloatingHud("বলুন, আমি শুনছি", 3000);
    } else if (result.type === "cancel") {
      window.JarvisAndroid?.stopVoiceRecognition();
      appendBotMessage("শোনা বন্ধ করেছি।");
    } else if (result.type === "execute") {
      for (const command of result.commands) await handleUserCommand(command, { current, phoneSession: true });
    }
  } catch (error) {
    if (current()) speakBangla("দুঃখিত, নির্দেশটি সম্পন্ন করা যায়নি। আবার বলুন।");
  } finally {
    if (current()) window.JarvisAndroid?.voiceCommandFinished();
  }
};
window.onAndroidVoiceSessionEnded = function () {
  phoneSessionGeneration++;
  voiceSession.clear();
};

// Native action results are shown as well as spoken; no screen contents are included.
window.onNativeActionResult = (message) => {
  if (message) appendBotMessage(String(message), "", "Android কাজের ফল");
};

// ----------------------------------------------------------------------------
// UI Rendering Helpers
// ----------------------------------------------------------------------------
function escapeHtml(str = "") {
  return String(str)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function formatBotText(str = "") {
  return escapeHtml(str).replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>").replace(/\n/g, "<br>");
}

function appendUserMessage(text) {
  const div = document.createElement("div");
  div.className = "msg user";
  div.innerHTML = `<div class="msg-meta">👤 ${escapeHtml(brain.ownerName)}</div><div>${escapeHtml(text)}</div>`;
  els.chatStream.appendChild(div);
  div.scrollIntoView({ behavior: "smooth", block: "end" });
}

function appendBotMessage(text, extraCardHtml = "", sourceBadge = "") {
  const div = document.createElement("div");
  div.className = "msg bot";
  const metaLabel = sourceBadge
    ? `🤖 ${escapeHtml(brain.assistantName)} • <span>${escapeHtml(sourceBadge)}</span>`
    : `🤖 ${escapeHtml(brain.assistantName)}`;
  div.innerHTML = `
    <div class="msg-meta">${metaLabel}</div>
    <div>${formatBotText(text)}</div>
    ${extraCardHtml}
  `;
  els.chatStream.appendChild(div);
  div.scrollIntoView({ behavior: "smooth", block: "end" });
}

// ----------------------------------------------------------------------------
// Intent Parsers: WhatsApp, Open App, Music, Time/Date, Weather, Call
// ----------------------------------------------------------------------------
function parseWhatsAppIntent(text) {
  const lower = text.toLowerCase();
  const hasWaKeyword =
    lower.includes("whatsapp") ||
    lower.includes("হোয়াটসঅ্যাপ") ||
    lower.includes("হোয়াটসঅ্যাপ") ||
    lower.includes("ওয়াটসঅ্যাপ") ||
    lower.includes("হোয়াটস আপ");

  const hasMsgKeyword =
    lower.includes("মেসেজ") ||
    lower.includes("লিখে") ||
    lower.includes("পাঠাও") ||
    lower.includes("বলো") ||
    lower.includes("message") ||
    lower.includes("send");

  if (!hasWaKeyword) {
    return null;
  }

  // Check if user only said "whatsapp খোলো" without any message
  if (
    hasWaKeyword &&
    !hasMsgKeyword &&
    (lower.includes("খোল") || lower.includes("ওপেন") || lower.includes("চালু") || lower.includes("open"))
  ) {
    return { onlyOpen: true, phone: "", contactName: "", message: "" };
  }

  // Extract phone number if present
  const norm = toEnglishDigits(text);
  const phoneMatch = norm.match(/(\+?8801\d{9}|01\d{9}|\+?\d{10,14})/);
  let phone = phoneMatch ? phoneMatch[1] : "";
  let matchedContactName = "";

  // Check saved contacts in Brain
  if (!phone) {
    for (const c of brain.contacts) {
      if (c.name && text.toLowerCase().includes(c.name.toLowerCase())) {
        matchedContactName = c.name;
        if (c.phone) phone = toEnglishDigits(c.phone).replace(/[^\d+]/g, "");
        break;
      }
    }
  }

  if (phone && phone.startsWith("01") && phone.length === 11) {
    phone = "88" + phone;
  } else if (phone) {
    phone = phone.replace(/^\+/, "");
  }

  // Extract the message body smartly from natural Bangla phrasing
  let msg = text;

  // Pattern A: quoted text "..."
  const quoted = text.match(/["“”'‘’](.+?)["“”'‘’]/);
  if (quoted) {
    msg = quoted[1];
  } else if (text.includes("এটা লিখে") || text.includes("লিখে মেসেজ")) {
    // e.g. "whatsapp খোলো কেমন আছো এটা লিখে মেসেজ দাও" OR "whatsapp খোলো এটা লিখে মেসেজ দাও যে আমি আসছি"
    const afterJe = text.match(/(?:মেসেজ দাও|মেসেজ পাঠাও|লিখো|লেখো)\s*(?:যে|:|-)\s*(.+)$/i);
    if (afterJe) {
      msg = afterJe[1];
    } else {
      msg = text
        .replace(/whatsapp|হোয়াটসঅ্যাপে?|হোয়াটসঅ্যাপে?|ওয়াটসঅ্যাপে?|খোলো|খোল|ওপেন করো|ওপেন কর|এটা লিখে|লিখে|মেসেজ দাও|মেসেজ পাঠাও|পাঠাও/gi, "")
        .trim();
    }
  } else {
    const afterTrigger =
      text.match(/(?:মেসেজ দাও|মেসেজ পাঠাও|লিখে পাঠাও|লিখো|লেখো|বলো|send)\s*(?:যে|:|-)?\s*(.+)$/i);
    if (afterTrigger) {
      msg = afterTrigger[1].trim();
    } else {
      msg = text
        .replace(/whatsapp|হোয়াটসঅ্যাপে?|হোয়াটসঅ্যাপে?|খোলো|ওপেন করো|মেসেজ দাও|মেসেজ পাঠাও/gi, "")
        .trim();
    }
  }

  if (matchedContactName) {
    msg = msg.replace(new RegExp(`${matchedContactName}(?:-কে| কে)?`, "gi"), "").trim();
  }
  if (phoneMatch) {
    msg = msg.replace(phoneMatch[1], "").replace(/নাম্বারে|নম্বরে/g, "").trim();
  }

  return {
    onlyOpen: !msg,
    phone,
    contactName: matchedContactName,
    message: msg || "হ্যালো!"
  };
}

function parseMusicIntent(text) {
  const lower = text.toLowerCase();
  const isSongCmd =
    ((lower.includes("গান") || lower.includes("গজল") || lower.includes("নাশিদ") || lower.includes("মিউজিক") || lower.includes("ভিডিও") || lower.includes("गाना") || lower.includes("गीत") || lower.includes("वीडियो") || lower.includes("video") || lower.includes("song") || lower.includes("music")) &&
      (lower.includes("চালু") || lower.includes("চালাও") || lower.includes("লাগাও") || lower.includes("বাজাও") || lower.includes("প্লে") || lower.includes("শোনাও") || lower.includes("चलाओ") || lower.includes("बजाओ") || lower.includes("play") || lower.includes("দাও"))) ||
    lower.startsWith("play ");

  if (!isSongCmd) return null;
  return text;
}

function parseWeatherIntent(text) {
  const lower = text.toLowerCase();
  if (
    lower.includes("আবহাওয়া") ||
    lower.includes("আবহাওয়া") ||
    lower.includes("তাপমাত্রা") ||
    lower.includes("বৃষ্টি হবে") ||
    lower.includes("গরম কেমন") ||
    lower.includes("ঠান্ডা কেমন") ||
    lower.includes("weather") ||
    lower.includes("temperature")
  ) {
    return true;
  }
  return false;
}

function parseOpenAppIntent(text) {
  const lower = text.toLowerCase();
  const hasOpenWord =
    lower.includes("খোল") ||
    lower.includes("খোলো") ||
    lower.includes("ওপেন") ||
    lower.includes("চালু কর") ||
    lower.includes("চালু করো") ||
    lower.includes("खोलो") ||
    lower.includes("खोल") ||
    lower.includes("open ");

  if (!hasOpenWord || /[?？]|পারবে|পারো|সক্ষম|can you|could you/.test(lower)) return null;

  for (const app of APP_TARGETS) {
    if (app.keywords.some((kw) => lower.includes(kw))) {
      return app;
    }
  }

  // Direct website open e.g. "open google.com" or "দারাজ ওপেন করো"
  const domainMatch = lower.match(/([a-z0-9-]+\.(?:com|org|net|bd|io|ai))/i);
  if (domainMatch) {
    return {
      name: domainMatch[1],
      webUrl: `https://${domainMatch[1]}`,
      pkg: "",
      icon: "🌐"
    };
  }
  return null;
}

function parsePhoneCallIntent(text) {
  const norm = toEnglishDigits(text.toLowerCase());
  if (!(norm.includes("কল দাও") || norm.includes("ফোন দাও") || norm.includes("কল করো") || norm.startsWith("call "))) {
    return null;
  }
  const numMatch = norm.match(/(\+?\d{5,15})/);
  if (numMatch) return { phone: numMatch[1], name: numMatch[1] };
  for (const c of brain.contacts) {
    if (c.name && text.toLowerCase().includes(c.name.toLowerCase()) && c.phone) {
      return { phone: toEnglishDigits(c.phone), name: c.name };
    }
  }
  return null;
}

function parseDateTimeIntent(text) {
  const lower = text.toLowerCase();
  if (
    lower.includes("কয়টা বাজে") ||
    lower.includes("কয়টা বাজে") ||
    lower.includes("এখন সময় কত") ||
    lower.includes("সময় কত") ||
    lower.includes("আজকে কী বার") ||
    lower.includes("আজকের তারিখ") ||
    lower.includes("what time") ||
    lower.includes("today's date")
  ) {
    const now = new Date();
    const timeStr = now.toLocaleTimeString("bn-BD", { hour: "numeric", minute: "2-digit", hour12: true });
    const dateStr = now.toLocaleDateString("bn-BD", {
      weekday: "long",
      year: "numeric",
      month: "long",
      day: "numeric"
    });
    return `এখন সময় **${timeStr}** এবং আজ **${dateStr}**।`;
  }
  return null;
}

// ----------------------------------------------------------------------------
// Screen Action Watching & Autonomous Replay Engine
// ----------------------------------------------------------------------------
function renderWatchedPreview() {
  if (els.watchStepCount) {
    els.watchStepCount.textContent = toBanglaDigits(currentWatchedSteps.length);
  }
  if (els.demoRecordedSteps) {
    els.demoRecordedSteps.innerHTML = currentWatchedSteps.length
      ? currentWatchedSteps
          .map((st, idx) => `✅ ধাপ ${toBanglaDigits(idx + 1)}: <strong>${escapeHtml(st.label)}</strong>`)
          .join("<br>")
      : "👁️ অপেক্ষা করছি... উপরে অ্যাপ বাটনে চাপুন বা গান লিখে সার্চ করে দেখান।";
  }
}

function startScreenWatching() {
  isWatchingScreen = true;
  currentWatchedSteps = [];
  els.watchBanner?.classList.add("active");
  if (els.startWatchBtn) els.startWatchBtn.style.display = "none";
  if (els.stopWatchBtn) els.stopWatchBtn.style.display = "inline-flex";
  els.floatingReactor?.classList.add("watching");
  if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = "👁️";
  showFloatingHud("👁️ স্ক্রিন দেখছি ও শিখছি...", 0);
  renderWatchedPreview();

  // Notify Native Android Accessibility Learner if inside APK
  if (hasAndroidBridge() && typeof window.JarvisAndroid.startWatchingScreen === "function") {
    window.JarvisAndroid.startWatchingScreen();
  }
}

function finishScreenWatching(customTriggerName = "") {
  isWatchingScreen = false;
  els.watchBanner?.classList.remove("active");
  if (els.startWatchBtn) els.startWatchBtn.style.display = "inline-flex";
  if (els.stopWatchBtn) els.stopWatchBtn.style.display = "none";
  els.floatingReactor?.classList.remove("watching");
  if (els.floatingCoreIcon) els.floatingCoreIcon.textContent = "⚡";

  if (hasAndroidBridge() && typeof window.JarvisAndroid.stopWatchingScreen === "function") {
    window.JarvisAndroid.stopWatchingScreen();
  }

  if (currentWatchedSteps.length === 0) {
    showFloatingHud("⚡ কোনো ধাপ রেকর্ড হয়নি", 3000);
    return null;
  }

  const lastSongStep = [...currentWatchedSteps].reverse().find((s) => s.query);
  const autoName =
    customTriggerName ||
    (lastSongStep ? `সার্চ ও গান চালু (${lastSongStep.query})` : `শেখা স্ক্রিন অ্যাকশন #${(brain.learnedMacros?.length || 0) + 1}`);

  const saved = saveWatchedMacro(brain, {
    name: autoName,
    triggers: [
      autoName,
      "আমি যেভাবে সার্চ করছি",
      "যেভাবে গান চালু করছি",
      "আগের মতো গান চালু করো"
    ],
    steps: currentWatchedSteps
  });

  currentWatchedSteps = [];
  renderWatchedPreview();
  refreshBrainUI();
  showFloatingHud("🧠 নতুন কাজটি ব্রেনে সেভ হয়েছে!", 4000);
  return saved;
}

function recordWatchedStep(stepObj) {
  if (!isWatchingScreen) return;
  currentWatchedSteps.push(stepObj);
  renderWatchedPreview();
  showFloatingHud(`👁️ শিখলাম: ${stepObj.label}`, 3000);
}

// Hook called by Native Android AccessibilityService when user searches/plays in another app!
window.onAndroidWatchedStep = function (pkgName, actionText) {
  if (!isWatchingScreen) return;
  if (pkgName && (!currentWatchedSteps.length || currentWatchedSteps[currentWatchedSteps.length - 1].pkg !== pkgName)) {
    recordWatchedStep({
      type: "open_app",
      pkg: pkgName,
      target: pkgName.includes("youtube") ? "YouTube" : pkgName,
      url: pkgName.includes("youtube") ? "https://m.youtube.com" : "",
      label: `অ্যাপ ওপেন (${pkgName})`
    });
  }
  if (actionText && actionText.trim().length >= 2) {
    recordWatchedStep({
      type: "search_play",
      query: actionText.trim(),
      label: `সার্চ ও প্লে: "${actionText.trim()}"`
    });
  }
};

async function executeLearnedMacro(macro, overrideQuery = "") {
  setReactorMode("thinking", `নিজের শেখা ব্রেন থেকে "${macro.name}" ধাপগুলো চালু করছি...`);
  const stepsSummary = [];
  let playedCardHtml = "";
  let finalSpokenSong = "";

  for (const step of macro.steps || []) {
    if (step.type === "open_app") {
      stepsSummary.push(`১️⃣ অ্যাপ ওপেন: **${step.target || "মিউজিক অ্যাপ"}**`);
      if (hasAndroidBridge() && step.pkg && typeof window.JarvisAndroid.openApp === "function") {
        window.JarvisAndroid.openApp(step.pkg, step.url || "");
      }
    } else if (step.type === "search_play") {
      const q = overrideQuery || step.query || "Bangla Song";
      finalSpokenSong = q;
      stepsSummary.push(`২️⃣ সার্চ বক্সে লেখা ও গান চালু: **"${q}"**`);
      const song = await searchPlayableMusic(q);

      if (hasAndroidBridge() && typeof window.JarvisAndroid.playYouTube === "function") {
        window.JarvisAndroid.playYouTube(song.query);
      }

      if (song.videoId) {
        playedCardHtml = `
          <div class="action-card">
            <div class="action-card-title">🧠 শেখা ব্রেন থেকে স্বয়ংক্রিয়ভাবে চালু: ${escapeHtml(song.title)}</div>
            <div class="yt-frame-wrap">
              <iframe
                src="https://www.youtube-nocookie.com/embed/${song.videoId}?autoplay=1&rel=0"
                allow="autoplay; encrypted-media; picture-in-picture"
                allowfullscreen>
              </iframe>
            </div>
            <div class="action-btn-row">
              <a class="act-btn youtube" href="${song.ytUrl}" target="_blank" rel="noopener">▶️ YouTube অ্যাপে দেখুন</a>
            </div>
          </div>`;
      } else {
        playedCardHtml = `
          <div class="action-card">
            <div class="action-card-title">🧠 শেখা ব্রেন থেকে সার্চ ও প্লে: "${escapeHtml(song.query)}"</div>
            <div class="action-btn-row">
              <a class="act-btn youtube" href="${song.ytUrl}" target="_blank" rel="noopener">▶️ সরাসরি YouTube-এ চালু করুন</a>
            </div>
          </div>`;
        window.open(song.ytUrl, "_blank", "noopener");
      }
    }
  }

  const reply = `বস! আপনি যেভাবে স্ক্রিনে অ্যাপ ওপেন করে সার্চ ও গান চালু করা শিখিয়েছিলেন, আমি নিজের ব্রেন থেকে হুবহু সেভাবেই কাজটি সম্পন্ন করেছি:\n${stepsSummary.join("\n")}`;
  appendBotMessage(reply, playedCardHtml, "অটোনোমাস স্ক্রিন-লার্নিং ব্রেন");
  speakBangla(
    finalSpokenSong
      ? `আপনার শেখানো নিয়মে নিজের ব্রেন দিয়ে ${finalSpokenSong} সার্চ করে চালু করেছি বস!`
      : `আপনার শেখানো নিয়মে কাজটি সম্পন্ন করেছি বস!`
  );
}

// ----------------------------------------------------------------------------
// Main Command Execution Pipeline
// ----------------------------------------------------------------------------
export async function handleUserCommand(rawInput, { current = () => true, phoneSession = false } = {}) {
  const text = rawInput.trim();
  if (!text) return;

  els.userInput.value = "";
  appendUserMessage(text);
  setReactorMode("thinking", `${brain.assistantName}-এর নিউরাল ব্রেন প্রসেস করছে...`);

  // Every interaction grows the Neural Brain XP!
  addBrainXP(brain, 6);
  refreshBrainUI();

  const lower = text.toLowerCase();

  // Explicit navigation is handled locally rather than interpreted as a chat question.
  if (/মেসেঞ্জার|messenger|मैसेंजर/i.test(text) && /পাঠা|লিখে|লিখো|লেখো|send|compose|reply|भेज|लिख/i.test(text)) {
    const reply = "Messenger-এ মেসেজ লেখা বা পাঠানো এই নির্দেশে সমর্থিত নয়। নিজে পাঠান।";
    appendBotMessage(reply); speakBangla(reply); return;
  }
  const facebookSection = parseFacebookSection(text);
  if (facebookSection) {
    if (hasAndroidBridge() && typeof window.JarvisAndroid.openFacebookSection === "function") {
      appendBotMessage("Facebook-এর দৃশ্যমান অপশনটি পরীক্ষা করছি।");
      window.JarvisAndroid.openFacebookSection(facebookSection);
    } else {
      const reply = "Facebook অপশন বাছতে Android APK ও Accessibility চালু করতে হবে।";
      appendBotMessage(reply); speakBangla(reply);
    }
    return;
  }
  const messagesTarget = parseMessengerNavigation(text);
  if (messagesTarget) {
    if (hasAndroidBridge() && typeof window.JarvisAndroid.openFacebookMessages === "function") {
      appendBotMessage("মেসেজ অপশনটি পরীক্ষা করছি।");
      window.JarvisAndroid.openFacebookMessages(messagesTarget === "messenger");
    } else {
      const reply = "এই কাজের জন্য Android APK এবং Facebook-এ Accessibility প্রয়োজন।";
      appendBotMessage(reply); speakBangla(reply);
    }
    return;
  }


  // Explicit screen requests are handled on-device, never forwarded to cloud AI.
  const screenMode = getScreenReadMode(text);
  const scrollDirection = parseScreenScroll(text);
  const buttonClick = parseScreenButtonClick(text);
  const navigation = parseSystemNavigation(text);
  if (screenMode || scrollDirection || buttonClick || navigation) {
    if (!hasAndroidBridge() || typeof window.JarvisAndroid.performScreenAction !== "function") {
      const reply = "এই স্ক্রিন ফিচারটি Android অ্যাপে Accessibility চালু থাকলে ব্যবহার করা যাবে।";
      appendBotMessage(reply);
      speakBangla(reply);
    } else {
      appendBotMessage("দৃশ্যমান স্ক্রিনে আপনার নির্দেশটি পরীক্ষা করছি।");
      const action = screenMode ? "read:" + screenMode : scrollDirection ? "scroll:" + scrollDirection : navigation ? "global:" + navigation : "click";
      window.JarvisAndroid.performScreenAction(action, buttonClick?.label || "");
    }
    return;
  }

  // Select one of the first three currently visible YouTube videos, never a search guess.
  const videoPosition = getVisibleYouTubePosition(text);
  if (videoPosition) {
    if (hasAndroidBridge() && typeof window.JarvisAndroid.playVisibleYouTubeResult === "function") {
      appendBotMessage("দৃশ্যমান ভিডিওটি পরীক্ষা করছি।");
      window.JarvisAndroid.playVisibleYouTubeResult(videoPosition);
    } else {
      const reply = "দৃশ্যমান ভিডিও বাছতে Android APK ও Accessibility চালু করতে হবে।";
      appendBotMessage(reply); speakBangla(reply);
    }
    return;
  }

  if (hasUnresolvedVideoOrdinal(text)) {
    const reply = "যে ভিডিওটি চান তা নিশ্চিত করতে পারছি না। YouTube-এর দৃশ্যমান তালিকা খুলে প্রথম, দ্বিতীয় বা তৃতীয় ভিডিও বলুন।";
    appendBotMessage(reply); speakBangla(reply); return;
  }

  const socialApp = parseSocialAppLaunch(text);
  if (socialApp && hasAndroidBridge() && typeof window.JarvisAndroid.openSocialApp === "function") {
    appendBotMessage(socialApp === "facebook" ? "Facebook খোলার চেষ্টা করছি।" : "YouTube খোলার চেষ্টা করছি।");
    window.JarvisAndroid.openSocialApp(socialApp);
    return;
  }

  if ((/mx|এমএক্স|ম্যাক্স/i.test(text)) && /ফোল্ডার|folder/i.test(text)) {
    const reply = "MX Player-এর ফোল্ডার স্বয়ংক্রিয়ভাবে খোলার কাজটি এখনো সমর্থিত নয়। ফোল্ডারটি নিজে খুলুন।";
    appendBotMessage(reply);
    speakBangla(reply);
    return;
  }

  // 0A. Command to START watching user's screen actions
  if (
    (lower.includes("স্ক্রিনে") || lower.includes("দেখে") || lower.includes("কী করছি") || lower.includes("কি করছি")) &&
    (lower.includes("শেখো") || lower.includes("শিখবে") || lower.includes("শিখে নাও") || lower.includes("খেয়াল করো") || lower.includes("দেখো"))
  ) {
    startScreenWatching();
    // Switch to Watch tab so user can immediately demonstrate or go to another app
    document.querySelector('[data-tab-target="panelWatch"]')?.click();
    const reply =
      "জি বস! আমার **স্ক্রিন লার্নিং চোখ (👁️)** চালু করেছি। আপনি এখন যেভাবে অ্যাপ ওপেন করবেন, সার্চ করবেন ও গান চালু করবেন—আমি সব মনোযোগ দিয়ে দেখে নিজের ব্রেনে শিখে রাখব! কাজ শেষ হলে **'শেখা শেষ'** বলবেন বা বাটনে চাপবেন।";
    appendBotMessage(reply, "", "স্ক্রিন অবজারভার কোর");
    speakBangla("জি বস, আমি এখন আপনার স্ক্রিনের কাজ দেখে শিখছি। আপনি করে দেখান!");
    return;
  }

  // 0B. Command to STOP / SAVE watched screen actions
  if (isWatchingScreen && (lower.includes("শেখা শেষ") || lower.includes("সেভ করো") || lower.includes("মনে রাখো এটা"))) {
    const saved = finishScreenWatching();
    const reply = saved
      ? `দারুণ বস! আমি আপনার করা **${saved.name}** এর প্রতিটি ধাপ আমার নিজস্ব ব্রেনে স্থায়ীভাবে শিখে নিয়েছি (+৪০ XP)। এখন যেকোনো সময় **"আমি যেভাবে সার্চ করে গান চালু করছি সেভাবে করো"** বললেই আমি নিজে করে দেব!`
      : "বস, এখনো কোনো ধাপ দেখা হয়নি। আগে একবার সার্চ বা গান প্লে করে দেখান!";
    appendBotMessage(reply, "", "স্ক্রিন অবজারভার কোর");
    speakBangla(reply);
    return;
  }

  // 0C. Replay Learned Screen Workflow ("আমি যেভাবে সার্চ করছি ও গান চালু করছি সেভাবে করো")
  const macroHit = matchLearnedMacro(text, brain);
  if (macroHit && phoneSession) {
    speakBangla("এই কথোপকথনে সংরক্ষিত বহু ধাপের কাজ চালানো সমর্থিত নয়। আলাদা নির্দেশ দিন।");
    return;
  }
  if (macroHit) {
    await executeLearnedMacro(macroHit.macro, macroHit.overrideQuery);
    return;
  }

  // If currently watching screen, also record what user searches/plays via chat!
  if (isWatchingScreen) {
    if (parseMusicIntent(text)) {
      recordWatchedStep({ type: "open_app", target: "YouTube", url: "https://m.youtube.com", label: "মিউজিক প্লেয়ার ওপেন" });
      recordWatchedStep({ type: "search_play", query: text, label: `গান সার্চ ও চালু: "${text}"` });
    }
  }

  // 1. Check Autonomous Self-Learning Commands first ("আমার নাম...", "মনে রেখো...", "যখন বলব...")
  const learnResult = tryAutonomousLearning(text, brain);
  if (learnResult.learned) {
    refreshBrainUI();
    appendBotMessage(learnResult.reply, "", "নিউরাল সেলফ-লার্নিং কোর");
    speakBangla(learnResult.reply);
    return;
  }

  // 2. Check Custom Learned Skills & Personal Memory
  const memoryHit = matchLearnedSkillOrMemory(text, brain);
  if (memoryHit) {
    if (memoryHit.type === "skill") {
      const sk = memoryHit.skill;
      appendBotMessage(sk.response, "", "কাস্টম শেখানো ব্রেন স্কিল");
      speakBangla(sk.response);
      return;
    }
    if (memoryHit.type === "memory") {
      appendBotMessage(memoryHit.reply, "", "পার্সোনাল মেমোরি ব্রেন");
      speakBangla(memoryHit.reply);
      return;
    }
  }

  // 3. WhatsApp Open / Message Automation
  const waIntent = parseWhatsAppIntent(text);
  if (waIntent) {
    if (waIntent.onlyOpen) {
      const waUrl = "https://wa.me/";
      if (hasAndroidBridge() && window.JarvisAndroid.openApp) {
        window.JarvisAndroid.openApp("com.whatsapp", waUrl);
      } else {
        window.open(waUrl, "_blank", "noopener");
      }
      const reply = "হোয়াটসঅ্যাপ ওপেন করছি বস!";
      const card = `
        <div class="action-card">
          <div class="action-card-title">💬 WhatsApp লঞ্চার</div>
          <div class="action-btn-row">
            <a class="act-btn whatsapp" href="${waUrl}" target="_blank" rel="noopener">💬 WhatsApp খুলুন</a>
          </div>
        </div>`;
      appendBotMessage(reply, card, "অ্যাপ অটোমেশন");
      speakBangla(reply);
      return;
    }

    const encodedMsg = encodeURIComponent(waIntent.message);
    const waLink = waIntent.phone
      ? `https://wa.me/${waIntent.phone}?text=${encodedMsg}`
      : `https://wa.me/?text=${encodedMsg}`;

    // If running inside our Native Android APK with Accessibility / Direct Intent
    let autoSent = false;
    if (hasAndroidBridge() && typeof window.JarvisAndroid.sendWhatsApp === "function") {
      try {
        window.JarvisAndroid.sendWhatsApp(waIntent.phone || "", waIntent.message);
        autoSent = true;
      } catch {
        autoSent = false;
      }
    } else {
      window.open(waLink, "_blank", "noopener");
    }

    const targetLabel = waIntent.contactName
      ? `${waIntent.contactName}${waIntent.phone ? ` (${waIntent.phone})` : " (নাম্বার সেভ করলে সরাসরি যাবে)"}`
      : waIntent.phone || "যেকোনো কন্টাক্ট";

    const reply = autoSent
      ? `বস, হোয়াটসঅ্যাপে "${waIntent.message}" মেসেজটি স্বয়ংক্রিয়ভাবে পাঠানোর জন্য প্রস্তুত করে ওপেন করেছি!`
      : `বস, হোয়াটসঅ্যাপে **"${waIntent.message}"** মেসেজটি লিখে তৈরি করে দিয়েছি! পপআপ ব্লক থাকলে নিচের সবুজ বাটনে ট্যাপ করলেই সরাসরি হোয়াটসঅ্যাপ খুলে যাবে।`;

    const card = `
      <div class="action-card">
        <div class="action-card-title">💬 WhatsApp স্মার্ট মেসেজ রেডি</div>
        <div style="font-size:0.86rem;color:#cbd5e1;">
          <strong>প্রাপক:</strong> ${escapeHtml(targetLabel)}<br>
          <strong>মেসেজ:</strong> "${escapeHtml(waIntent.message)}"
        </div>
        <div class="action-btn-row">
          <a class="act-btn whatsapp" href="${waLink}" target="_blank" rel="noopener">🚀 এখনই WhatsApp-এ পাঠান</a>
        </div>
      </div>`;
    appendBotMessage(reply, card, "WhatsApp কন্ট্রোলার");
    speakBangla(`হোয়াটসঅ্যাপে ${waIntent.message} লিখে মেসেজ প্রস্তুত করেছি।`);
    return;
  }

  // A search-only request must not start playback or auto-click a result.
  if (/ইউটিউব|youtube/i.test(text) && /সার্চ|search/i.test(text) && !/চালু|চালাও|লাগাও|প্লে|play|বাজাও|শোনাও/i.test(text)) {
    const query = extractYouTubeQuery(text) || lastYouTubeQuery;
    if (!query) {
      const reply = "কোন শিল্পী, গান বা বিষয় সার্চ করব? নামটি বলুন।";
      appendBotMessage(reply);
      speakBangla(reply);
      return;
    }
    lastYouTubeQuery = query;
    if (hasAndroidBridge() && typeof window.JarvisAndroid.searchYouTube === "function") {
      window.JarvisAndroid.searchYouTube(query);
    } else {
      window.open(`https://www.youtube.com/results?search_query=${encodeURIComponent(query)}`, "_blank", "noopener");
    }
    appendBotMessage(`YouTube-এ **${query}** সার্চ করছি।`);
    speakBangla("ইউটিউবে সার্চ করছি।");
    return;
  }

  // 4. Search first, then open the first available video (or show search results).
  const musicQuery = parseMusicIntent(text);
  if (musicQuery) {
    const query = extractYouTubeQuery(musicQuery);
    if (!query) {
      const reply = "কোন শিল্পী বা কী ধরনের গান চান? নাম বা ক্যাটাগরিটি বলুন।";
      appendBotMessage(reply);
      speakBangla(reply);
      return;
    }
    setReactorMode("thinking", "গান খুঁজছি...");
    lastYouTubeQuery = query;
    const searchQuery = /ভিডিও|वीडियो|video/i.test(text) ? query : `${query} গান`;
    const song = await searchPlayableMusic(searchQuery);
    if (!current()) return;
    const safeUrl = escapeHtml(song.ytUrl);
    if (hasAndroidBridge() && typeof window.JarvisAndroid.openYouTubeResult === "function") {
      window.JarvisAndroid.openYouTubeResult(song.query, song.videoId || "");
    } else {
      window.open(song.ytUrl, "_blank", "noopener");
    }
    const reply = song.videoId
      ? `প্রথম পাওয়া ভিডিও **${song.title}** YouTube-এ খোলার চেষ্টা করছি।`
      : `**${song.query}**-এর সার্চ ফলাফল খুলছি। Accessibility চালু থাকলে প্রথম ভিডিও খোলার চেষ্টা করব; না পারলে নিজে নির্বাচন করুন।`;
    const card = `<div class="action-card"><div class="action-card-title">🎵 ${escapeHtml(song.query)}</div><div class="action-btn-row"><a class="act-btn youtube" href="${safeUrl}" target="_blank" rel="noopener">▶️ YouTube-এ খুলুন</a></div></div>`;
    appendBotMessage(reply, card, "মিউজিক ও ইউটিউব ইঞ্জিন");
    speakBangla(reply);
    return;
  }

  // 5. Live Weather Search
  if (parseWeatherIntent(text)) {
    setReactorMode("thinking", "ইন্টারনেট থেকে আজকের লাইভ আবহাওয়া আনছি...");
    try {
      const w = await fetchLiveWeather(text, brain);
      if (!current()) return;
      const card = `
        <div class="action-card">
          <div class="action-card-title">🌦️ ${escapeHtml(w.city)} — লাইভ আবহাওয়া রিপোর্ট</div>
          <div class="weather-grid">
            <div class="weather-stat">🌡️ তাপমাত্রা: <strong>${toBanglaDigits(w.temp)}°C</strong></div>
            <div class="weather-stat">🤔 অনুভূত: <strong>${toBanglaDigits(w.feels)}°C</strong></div>
            <div class="weather-stat">💧 আর্দ্রতা: <strong>${toBanglaDigits(w.humidity)}%</strong></div>
            <div class="weather-stat">☔ বৃষ্টির সম্ভাবনা: <strong>${toBanglaDigits(w.rainProb)}%</strong></div>
            <div class="weather-stat">💨 বাতাস: <strong>${toBanglaDigits(w.wind)} km/h</strong></div>
            <div class="weather-stat">📊 সর্বোচ্চ/সর্বনিম্ন: <strong>${toBanglaDigits(w.maxT)}°/${toBanglaDigits(w.minT)}°</strong></div>
          </div>
        </div>`;
      appendBotMessage(w.speechText, card, "লাইভ আবহাওয়া স্যাটেলাইট ডেটা");
      speakBangla(w.speechText);
      return;
    } catch {
      if (!current()) return;
      const errMsg = "দুঃখিত বস, এই মুহূর্তে আবহাওয়া সার্ভার থেকে ডেটা আনা যায়নি। ইন্টারনেট সংযোগ চেক করে আবার বলুন।";
      appendBotMessage(errMsg, "", "আবহাওয়া ইঞ্জিন");
      speakBangla(errMsg);
      return;
    }
  }

  // 6. Phone Call Intent
  const callIntent = parsePhoneCallIntent(text);
  if (callIntent) {
    const telUrl = `tel:${callIntent.phone}`;
    const card = `
      <div class="action-card">
        <div class="action-card-title">📞 ফোন কল ডায়ালার</div>
        <div class="action-btn-row">
          <a class="act-btn primary" href="${telUrl}">📞 ${escapeHtml(callIntent.name)}-কে কল করুন</a>
        </div>
      </div>`;
    window.location.href = telUrl;
    const reply = `${callIntent.name}-কে কল করার জন্য ডায়ালার ওপেন করছি।`;
    appendBotMessage(reply, card, "ফোন কন্ট্রোল");
    speakBangla(reply);
    return;
  }

  // 7. Open Any App / Website Intent
  const appTarget = parseOpenAppIntent(text);
  if (appTarget) {
    speakBangla(`আচ্ছা, ${appTarget.name} ওপেন করছি।`);
    if (hasAndroidBridge() && appTarget.pkg && typeof window.JarvisAndroid.openApp === "function") {
      window.JarvisAndroid.openApp(appTarget.pkg, appTarget.webUrl);
    } else {
      window.open(appTarget.webUrl, "_blank", "noopener");
    }
    const reply = `বস, **${appTarget.name}** ওপেন করছি!`;
    const card = `
      <div class="action-card">
        <div class="action-card-title">${appTarget.icon} ${escapeHtml(appTarget.name)} লঞ্চার</div>
        <div class="action-btn-row">
          <a class="act-btn primary" href="${appTarget.webUrl}" target="_blank" rel="noopener">${appTarget.icon} ${escapeHtml(appTarget.name)} খুলুন</a>
        </div>
      </div>`;
    appendBotMessage(reply, card, "সিস্টেম অ্যাপ লঞ্চার");
    return;
  }

  // 8. Time & Date
  const dtReply = parseDateTimeIntent(text);
  if (dtReply) {
    appendBotMessage(dtReply, "", "সিস্টেম ঘড়ি");
    speakBangla(dtReply);
    return;
  }

  // 9. Math / Calculator
  const mathRes = tryEvaluateMath(text);
  if (mathRes) {
    const reply = `হিসাবের ফলাফল হলো **${mathRes.banglaResult}** (${mathRes.expr} = ${mathRes.result})।`;
    appendBotMessage(reply, "", "নিউরাল ক্যালকুলেটর");
    speakBangla(`ফলাফল হলো ${mathRes.banglaResult}`);
    return;
  }

  // 10. General Question / Smart AI + Web Knowledge Search
  setReactorMode("thinking", "নেট ও এআই ব্রেন থেকে উত্তর খুঁজছি...");
  chatHistory.push({ role: "user", content: text });
  const aiAns = await askSmartAI(text, brain, chatHistory);
  if (!current()) return;
  chatHistory.push({ role: "assistant", content: aiAns.text });

  let linkCard = "";
  if (aiAns.link) {
    linkCard = `
      <div class="action-card">
        <div class="action-btn-row">
          <a class="act-btn ghost" href="${aiAns.link}" target="_blank" rel="noopener">📖 বিস্তারিত পড়ুন</a>
        </div>
      </div>`;
  }

  appendBotMessage(aiAns.text, linkCard, aiAns.source);
  speakBangla(aiAns.text);
}

// ----------------------------------------------------------------------------
// Brain Dashboard & Settings Sync
// ----------------------------------------------------------------------------
function refreshBrainUI() {
  const lvl = getBrainLevelInfo(brain.xp);
  els.assistantTitle.textContent = `${brain.assistantName} AI`;
  els.levelBadge.textContent = `Lv.${toBanglaDigits(lvl.level)}`;
  els.stageSub.textContent = `${lvl.stageTitle} • মালিক: ${brain.ownerName}`;

  if (els.xpFill) els.xpFill.style.width = `${lvl.currentLevelXp}%`;
  if (els.xpText) {
    els.xpText.textContent = `লেভেল ${toBanglaDigits(lvl.level)} (${lvl.stageTitle}) — ${toBanglaDigits(lvl.currentLevelXp)} / ১০০ XP`;
  }
  if (els.statLevel) els.statLevel.textContent = toBanglaDigits(lvl.level);
  if (els.statMemories) els.statMemories.textContent = toBanglaDigits(brain.memories.length);
  if (els.statSkills) {
    els.statSkills.textContent = toBanglaDigits((brain.customSkills?.length || 0) + (brain.learnedMacros?.length || 0));
  }

  // Voice & Wake-word toggle state
  if (els.voiceToggleBtn) {
    els.voiceToggleBtn.textContent = brain.voiceEnabled ? "🔊 অন" : "🔇 মিউট";
    els.voiceToggleBtn.classList.toggle("active", brain.voiceEnabled);
  }
  if (els.wakeWordBtn) {
    els.wakeWordBtn.textContent = hasAndroidBridge() ? "👂 ট্যাপ করে শুনুন" : (brain.wakeWordEnabled ? "👂 শুনছে..." : "👂 অটো-লিসেন");
    els.wakeWordBtn.classList.toggle("active", !hasAndroidBridge() && !!brain.wakeWordEnabled);
  }

  // Render Learned Screen Macros
  if (els.macroList) {
    els.macroList.innerHTML = (brain.learnedMacros || [])
      .map(
        (mac) => `
        <div class="memory-item" style="flex-wrap:wrap;">
          <div>
            <div>🤖 <strong>${escapeHtml(mac.name)}</strong></div>
            <div style="font-size:0.78rem;color:#94a9c9;margin-top:2px;">
              ধাপ: ${(mac.steps || []).map((st) => escapeHtml(st.label)).join(" → ")}
            </div>
          </div>
          <div style="display:flex;gap:6px;">
            <button class="act-btn primary" style="padding:5px 10px;font-size:0.78rem;" data-run-macro="${escapeHtml(mac.id)}">▶️ নিজে করে দেখাও</button>
            <button class="del-btn" data-del-macro="${escapeHtml(mac.id)}">মুছুন</button>
          </div>
        </div>`
      )
      .join("");
  }

  // Render Memories
  if (els.memoryList) {
    els.memoryList.innerHTML = brain.memories
      .map(
        (m) => `
        <div class="memory-item">
          <span>🧠 ${escapeHtml(m.fact)}</span>
          <button class="del-btn" data-del-mem="${escapeHtml(m.id)}">মুছুন</button>
        </div>`
      )
      .join("");
  }

  // Render Learned Skills
  if (els.skillList) {
    els.skillList.innerHTML = brain.customSkills
      .map(
        (s) => `
        <div class="memory-item">
          <span>⚡ <strong>"${escapeHtml(s.trigger)}"</strong> → ${escapeHtml(s.response)}</span>
          <button class="del-btn" data-del-skill="${escapeHtml(s.id)}">মুছুন</button>
        </div>`
      )
      .join("");
  }

  // Render Contacts
  if (els.contactList) {
    els.contactList.innerHTML = brain.contacts
      .map(
        (c) => `
        <div class="memory-item">
          <span>👤 <strong>${escapeHtml(c.name)}</strong> — ${escapeHtml(c.phone || "নাম্বার দেওয়া হয়নি")}</span>
          <button class="del-btn" data-del-contact="${escapeHtml(c.id)}">মুছুন</button>
        </div>`
      )
      .join("");
  }

  // Populate settings inputs
  if (els.cfgAssistantName) els.cfgAssistantName.value = brain.assistantName || "নিও";
  if (els.cfgOwnerName) els.cfgOwnerName.value = brain.ownerName || "বস";
  if (els.cfgCity) els.cfgCity.value = brain.defaultCity || "Dhaka";
  if (els.cfgRecognitionLanguage) els.cfgRecognitionLanguage.value = brain.recognitionLanguage || "bn-BD";
  if (els.cfgProvider) els.cfgProvider.value = brain.provider || "auto";
  if (els.cfgGeminiKey) els.cfgGeminiKey.value = brain.geminiKey || "";
  if (els.cfgGroqKey) els.cfgGroqKey.value = brain.groqKey || "";
}

// ----------------------------------------------------------------------------
// Draggable Full-Screen Floating Arc Reactor Physics
// ----------------------------------------------------------------------------
function initFloatingReactorDrag() {
  const wrap = els.floatingReactor;
  if (!wrap) return;

  let startX = 0;
  let startY = 0;
  let origLeft = 0;
  let origTop = 0;
  let moved = false;
  let pointerDown = false;

  const onDown = (clientX, clientY) => {
    pointerDown = true;
    moved = false;
    const rect = wrap.getBoundingClientRect();
    origLeft = rect.left;
    origTop = rect.top;
    startX = clientX;
    startY = clientY;
    wrap.style.right = "auto";
    wrap.style.left = `${origLeft}px`;
    wrap.style.top = `${origTop}px`;
    wrap.classList.add("dragging");
  };

  const onMove = (clientX, clientY) => {
    if (!pointerDown) return;
    const dx = clientX - startX;
    const dy = clientY - startY;
    if (Math.abs(dx) > 6 || Math.abs(dy) > 6) {
      moved = true;
    }
    const maxX = window.innerWidth - 74;
    const maxY = window.innerHeight - 78;
    const nextLeft = Math.max(6, Math.min(maxX, origLeft + dx));
    const nextTop = Math.max(6, Math.min(maxY, origTop + dy));
    wrap.style.left = `${nextLeft}px`;
    wrap.style.top = `${nextTop}px`;
    wrap.classList.toggle("left-docked", nextLeft < window.innerWidth / 2);
  };

  const onUp = () => {
    if (!pointerDown) return;
    pointerDown = false;
    wrap.classList.remove("dragging");
    if (!moved) {
      // Tapped the floating reactor -> Listen to user's voice command!
      toggleVoiceListening();
    } else {
      showFloatingHud("⚡ পজিশন সেট হয়েছে — ট্যাপ করে বলুন!", 2200);
    }
  };

  wrap.addEventListener("pointerdown", (e) => {
    e.preventDefault();
    wrap.setPointerCapture?.(e.pointerId);
    onDown(e.clientX, e.clientY);
  });
  wrap.addEventListener("pointermove", (e) => {
    if (!pointerDown) return;
    e.preventDefault();
    onMove(e.clientX, e.clientY);
  });
  wrap.addEventListener("pointerup", onUp);
  wrap.addEventListener("pointercancel", onUp);
}

// ----------------------------------------------------------------------------
// Event Listeners & Boot
// ----------------------------------------------------------------------------
function bindEvents() {
  initFloatingReactorDrag();

  // Wake Word Continuous Listen Toggle ("জারভিস" / "হে জারভিস")
  els.wakeWordBtn?.addEventListener("click", () => {
    if (hasAndroidBridge()) { toggleVoiceListening(); return; }
    brain.wakeWordEnabled = !brain.wakeWordEnabled;
    saveBrain(brain);
    refreshBrainUI();
    if (brain.wakeWordEnabled) {
      if (!recognition) recognition = initSpeechRecognition();
      try { recognition?.start(); } catch {}
      showFloatingHud("👂 'জারভিস' বলে ডাকলেই শুনব!", 4000);
    } else {
      try { recognition?.stop(); } catch {}
      showFloatingHud("⚡ ট্যাপ মোড চালু", 2500);
    }
  });

  // Watch & Learn Controls
  els.startWatchBtn?.addEventListener("click", () => {
    startScreenWatching();
    speakBangla("স্ক্রিন দেখা শুরু করেছি বস। নিচে অ্যাপ ওপেন ও গান সার্চ করে দেখান!");
  });

  const finishHandler = () => {
    const saved = finishScreenWatching();
    if (saved) {
      document.querySelector('[data-tab-target="panelChat"]')?.click();
      appendBotMessage(
        `✅ আপনার করে দেখানো **"${saved.name}"** আমার নিজস্ব ব্রেনে সেভ করে নিয়েছি! এখন চ্যাটে বা মুখে **"আমি যেভাবে সার্চ করে গান চালু করছি সেভাবে করো"** বললেই আমি নিজে করে দেখাব!`,
        "",
        "স্ক্রিন অবজারভার কোর"
      );
      speakBangla("আপনার কাজ দেখে নিজের ব্রেনে শিখে নিয়েছি বস!");
    }
  };
  els.stopWatchBtn?.addEventListener("click", finishHandler);
  els.finishWatchBtn?.addEventListener("click", finishHandler);

  // Interactive Sandbox Demonstration inside Watch Tab
  document.querySelectorAll("[data-demo-app]").forEach((btn) => {
    btn.addEventListener("click", () => {
      if (!isWatchingScreen) startScreenWatching();
      const appName = btn.getAttribute("data-demo-app") || "YouTube";
      const appUrl = btn.getAttribute("data-demo-url") || "https://m.youtube.com";
      recordWatchedStep({
        type: "open_app",
        target: appName,
        url: appUrl,
        label: `${appName} ওপেন করা হলো`
      });
    });
  });

  els.demoSearchPlayBtn?.addEventListener("click", async () => {
    const q = els.demoSearchInput?.value.trim() || "Bangla Hit Song";
    if (!isWatchingScreen) startScreenWatching();
    if (!currentWatchedSteps.some((s) => s.type === "open_app")) {
      recordWatchedStep({
        type: "open_app",
        target: "YouTube",
        url: "https://m.youtube.com",
        label: "মিউজিক প্লেয়ার ওপেন"
      });
    }
    recordWatchedStep({
      type: "search_play",
      query: q,
      label: `"${q}" সার্চ ও গান চালু`
    });
    els.demoSearchInput.value = "";
    const saved = finishScreenWatching(`সার্চ ও গান চালু (${q})`);
    document.querySelector('[data-tab-target="panelChat"]')?.click();
    if (saved) {
      await executeLearnedMacro(saved);
    }
  });

  // Launch Native System-Wide Overlay Service when inside Android APK
  els.launchSystemOverlayBtn?.addEventListener("click", () => {
    if (hasAndroidBridge() && typeof window.JarvisAndroid.enableFloatingOverlay === "function") {
      window.JarvisAndroid.enableFloatingOverlay();
    } else {
      appendBotMessage(
        "বস, ওয়েব ব্রাউজারের ভেতরে ডানপাশের নীল রিয়্যাক্টর সিম্বলটি এখনি আঙুল দিয়ে পুরো স্ক্রিনে উপরে-নিচে সরাতে পারবেন! আর ফোনের হোমস্ক্রিন ও অন্য সব অ্যাপের উপরে ভাসাতে **📱 Android APK** ট্যাব থেকে APK ইনস্টল করে নিন।"
      );
      document.querySelector('[data-tab-target="panelChat"]')?.click();
    }
  });
  document.getElementById("checkAccessibilityBtn")?.addEventListener("click", () => {
    const status = document.getElementById("accessibilityStatus");
    if (!status) return;
    if (!hasAndroidBridge() || typeof window.JarvisAndroid.isAccessibilityConnected !== "function") {
      status.textContent = "এই পরীক্ষা শুধু নতুন Android APK-তে পাওয়া যাবে।";
    } else {
      status.textContent = window.JarvisAndroid.isAccessibilityConnected()
        ? "নিও Accessibility সংযুক্ত আছে। অন্য অ্যাপের স্ক্রিনে কাজ করলে ফলাফল চ্যাটে দেখা যাবে।"
        : "নিও Accessibility সংযুক্ত নেই। সেটিংস খুলে নিও চালু করুন।";
    }
  });

  document.getElementById("openAccessibilitySettingsBtn")?.addEventListener("click", () => {
    if (hasAndroidBridge() && typeof window.JarvisAndroid.openAccessibilitySettings === "function") {
      window.JarvisAndroid.openAccessibilitySettings();
    } else {
      appendBotMessage("এই সেটিংস শুধু Android APK-তে পাওয়া যাবে।");
    }
  });
  // Tabs
  document.querySelectorAll("[data-tab-target]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.getAttribute("data-tab-target");
      document.querySelectorAll("[data-tab-target]").forEach((b) => b.classList.remove("active"));
      document.querySelectorAll(".tab-panel").forEach((p) => p.classList.remove("active"));
      btn.classList.add("active");
      document.getElementById(target)?.classList.add("active");
    });
  });

  // Reactor & Mic Click
  els.reactor?.addEventListener("click", toggleVoiceListening);
  els.micBtn?.addEventListener("click", toggleVoiceListening);

  // Send Text
  els.sendBtn?.addEventListener("click", () => handleUserCommand(els.userInput.value));
  els.userInput?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      handleUserCommand(els.userInput.value);
    }
  });

  // Quick Suggestion Chips
  document.querySelectorAll("[data-quick-cmd]").forEach((chip) => {
    chip.addEventListener("click", () => {
      const cmd = chip.getAttribute("data-quick-cmd");
      if (cmd) handleUserCommand(cmd);
    });
  });

  // Voice Mute/Unmute
  els.voiceToggleBtn?.addEventListener("click", () => {
    brain.voiceEnabled = !brain.voiceEnabled;
    if (!brain.voiceEnabled) window.speechSynthesis?.cancel();
    saveBrain(brain);
    refreshBrainUI();
  });

  // Add Memory manually
  els.addMemoryBtn?.addEventListener("click", () => {
    const val = els.memoryInput.value.trim();
    if (!val) return;
    brain.memories.unshift({ id: "m_" + Date.now(), fact: val, createdAt: Date.now() });
    els.memoryInput.value = "";
    addBrainXP(brain, 15);
    refreshBrainUI();
  });

  // Add Custom Skill manually
  els.addSkillBtn?.addEventListener("click", () => {
    const trig = els.skillTrigger.value.trim();
    const resp = els.skillResponse.value.trim();
    if (!trig || !resp) return;
    brain.customSkills.unshift({
      id: "sk_" + Date.now(),
      trigger: trig,
      response: resp,
      actionType: "none",
      actionPayload: ""
    });
    els.skillTrigger.value = "";
    els.skillResponse.value = "";
    addBrainXP(brain, 25);
    refreshBrainUI();
  });

  // Add Contact manually
  els.addContactBtn?.addEventListener("click", () => {
    const name = els.contactName.value.trim();
    const phone = els.contactPhone.value.trim();
    if (!name || !phone) return;
    brain.contacts.unshift({ id: "c_" + Date.now(), name, phone });
    els.contactName.value = "";
    els.contactPhone.value = "";
    addBrainXP(brain, 15);
    refreshBrainUI();
  });

  // Delegated Delete buttons in Brain tab
  document.addEventListener("click", (e) => {
    const memId = e.target.getAttribute?.("data-del-mem");
    if (memId) {
      brain.memories = brain.memories.filter((m) => m.id !== memId);
      saveBrain(brain);
      refreshBrainUI();
    }
    const skId = e.target.getAttribute?.("data-del-skill");
    if (skId) {
      brain.customSkills = brain.customSkills.filter((s) => s.id !== skId);
      saveBrain(brain);
      refreshBrainUI();
    }
    const cId = e.target.getAttribute?.("data-del-contact");
    if (cId) {
      brain.contacts = brain.contacts.filter((c) => c.id !== cId);
      saveBrain(brain);
      refreshBrainUI();
    }
    const delMacId = e.target.getAttribute?.("data-del-macro");
    if (delMacId) {
      brain.learnedMacros = (brain.learnedMacros || []).filter((m) => m.id !== delMacId);
      saveBrain(brain);
      refreshBrainUI();
    }
    const runMacId = e.target.getAttribute?.("data-run-macro");
    if (runMacId) {
      const mac = (brain.learnedMacros || []).find((m) => m.id === runMacId);
      if (mac) {
        document.querySelector('[data-tab-target="panelChat"]')?.click();
        executeLearnedMacro(mac);
      }
    }
  });

  // Export Brain JSON
  els.exportBrainBtn?.addEventListener("click", () => {
    const blob = new Blob([exportBrainJSON(brain)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${brain.assistantName}-brain-backup.json`;
    a.click();
    URL.revokeObjectURL(url);
  });

  // Import Brain JSON
  els.importBrainInput?.addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const txt = await file.text();
      brain = importBrainJSON(txt);
      refreshBrainUI();
      alert("ব্রেন মেমোরি সফলভাবে রিস্টোর হয়েছে!");
    } catch {
      alert("ব্রেন ফাইলটি পড়া যায়নি। সঠিক JSON ফাইল দিন।");
    }
  });

  // Save Settings
  els.saveSettingsBtn?.addEventListener("click", () => {
    brain.assistantName = els.cfgAssistantName.value.trim() || "নিও";
    brain.ownerName = els.cfgOwnerName.value.trim() || "বস";
    brain.defaultCity = els.cfgCity.value.trim() || "Dhaka";
    brain.recognitionLanguage = els.cfgRecognitionLanguage.value || "bn-BD";
    if (recognition) recognition.lang = brain.recognitionLanguage;
    if (hasAndroidBridge() && typeof window.JarvisAndroid.setRecognitionLanguage === "function") window.JarvisAndroid.setRecognitionLanguage(brain.recognitionLanguage);
    brain.provider = els.cfgProvider.value || "auto";
    brain.geminiKey = els.cfgGeminiKey.value.trim();
    brain.groqKey = els.cfgGroqKey.value.trim();
    saveBrain(brain);
    refreshBrainUI();
    alert("সেটিংস ও ব্রেন কনফিগারেশন সেভ হয়েছে!");
  });

  // PWA Install Prompt
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    if (els.installPwaBtn) els.installPwaBtn.style.display = "inline-flex";
  });

  els.installPwaBtn?.addEventListener("click", async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    els.installPwaBtn.style.display = "none";
  });
}

window.onLiveState = (enabled, message) => {
  const status = document.getElementById("liveStatus");
  if (status) status.textContent = message;
  const start = document.getElementById("startLiveBtn"), stop = document.getElementById("stopLiveBtn");
  if (start) start.disabled = enabled;
  if (stop) stop.disabled = !enabled;
};
function bindLiveSettings() {
  const input = document.getElementById("cfgLiveEndpoint");
  const start = document.getElementById("startLiveBtn"), stop = document.getElementById("stopLiveBtn");
  const bridge = hasAndroidBridge() ? window.JarvisAndroid : null;
  if (!bridge || typeof bridge.startLiveConversation !== "function") {
    start.disabled = stop.disabled = true;
    document.getElementById("liveStatus").textContent = "শুধু Android APK-তে পাওয়া যাবে।";
    return;
  }
  input.value = bridge.getLiveEndpoint();
  window.onLiveState(bridge.isLiveRunning(), bridge.isLiveRunning() ? "লাইভ কল চলছে।" : "লাইভ কল বন্ধ।");
  start.addEventListener("click", () => bridge.startLiveConversation(input.value.trim()));
  stop.addEventListener("click", () => bridge.stopLiveConversation());
}

// Independent Android wake controls. Voice wake is deliberately never auto-started.
window.onWakeWordState = (enabled, message) => {
  const checkbox = document.getElementById("cfgVoiceWake");
  if (checkbox) checkbox.checked = enabled;
  const status = document.getElementById("wakeStatus");
  if (status) status.textContent = message;
};
function bindWakeSettings() {
  const tap = document.getElementById("cfgTapWake");
  const voice = document.getElementById("cfgVoiceWake");
  const bridge = hasAndroidBridge() ? window.JarvisAndroid : null;
  if (!bridge || typeof bridge.setVoiceWakeEnabled !== "function") {
    if (tap) tap.disabled = true;
    if (voice) voice.disabled = true;
    return;
  }
  tap.checked = bridge.isTapWakeEnabled();
  voice.checked = bridge.isVoiceWakeEnabled();
  document.getElementById("wakeStatus").textContent = voice.checked ? "ভয়েস ওয়েক চালু।" : "ভয়েস ওয়েক বন্ধ।";
  tap.addEventListener("change", () => bridge.setTapWakeEnabled(tap.checked));
  voice.addEventListener("change", () => {
    const requested = voice.checked;
    if (requested) document.getElementById("wakeStatus").textContent = "অনুমতি পরীক্ষা করা হচ্ছে…";
    bridge.setVoiceWakeEnabled(requested);
  });
}

// Avoid showing a second in-app bubble when Android's system overlay is active.
window.onNativeOverlayChanged = (visible) => {
  // Android has exactly one native overlay; removing it must not reveal a second web bubble.
  if (els.floatingReactor) els.floatingReactor.style.display = hasAndroidBridge() ? "none" : "";
};

function bootAssistant() {
  if (hasAndroidBridge() && typeof window.JarvisAndroid.setRecognitionLanguage === "function") window.JarvisAndroid.setRecognitionLanguage(brain.recognitionLanguage || "bn-BD");
  if (hasAndroidBridge() && typeof window.JarvisAndroid.isOverlayVisible === "function") {
    window.onNativeOverlayChanged(window.JarvisAndroid.isOverlayVisible());
  }
  refreshBrainUI();
  bindEvents();
  bindWakeSettings();
  bindLiveSettings();

  if ("speechSynthesis" in window) {
    window.speechSynthesis.getVoices();
    window.speechSynthesis.onvoiceschanged = () => window.speechSynthesis.getVoices();
  }

  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("/assistant-sw.js").catch(() => {});
  }

  // Welcome message
  appendBotMessage(
    `আসসালামু আলাইকুম **${brain.ownerName}**! আমি **${brain.assistantName}** — আপনার নিজস্ব স্বয়ংসম্পূর্ণ এআই অ্যাসিস্ট্যান্ট।\n\nআপনি আমাকে মুখে বলে বা লিখে যা খুশি করাতে পারেন:\n• 💬 **"হোয়াটসঅ্যাপ খোলো কেমন আছো এটা লিখে মেসেজ দাও"**\n• 🎵 **"আমার সোনার বাংলা গানটা চালু করো"**\n• 🌦️ **"আজকের আবহাওয়া কেমন?"**\n• 📱 **"ইউটিউব ওপেন করো"** বা যেকোনো প্রশ্ন!\n• 🧠 **"মনে রেখো..."** বা **"যখন আমি বলব... তখন বলবে..."** বলে আমাকে প্রতিদিন আরও উন্নত করতে পারবেন!`
  );
}

bootAssistant();
