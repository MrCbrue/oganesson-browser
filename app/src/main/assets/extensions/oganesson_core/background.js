"use strict";

// Oganesson Core Built-in WebExtension
// Handles: (1) Dynamic Tor SOCKS5 proxy routing with remote DNS,
//          (2) Oganesson Shields domain-list blocking,
//          (3) Reader Mode article extraction messaging.

let torProxyConfig = {
  enabled: false,
  socksPort: 0,
  httpPort: 0,
};

let shieldsConfig = {
  enabled: true,
  blockedDomains: new Set(),
  allowlistedHosts: new Set(),
};

const port = browser.runtime.connectNative("oganesson_core");

port.onMessage.addListener((msg) => {
  if (!msg || typeof msg !== "object") return;
  switch (msg.type) {
    case "proxy":
      torProxyConfig = {
        enabled: Boolean(msg.enabled),
        socksPort: Number(msg.socksPort) || 0,
        httpPort: Number(msg.httpPort) || 0,
      };
      break;
    case "shields":
      shieldsConfig.enabled = Boolean(msg.enabled);
      if (Array.isArray(msg.blockedDomains)) {
        shieldsConfig.blockedDomains = new Set(msg.blockedDomains);
      }
      if (Array.isArray(msg.allowlistedHosts)) {
        shieldsConfig.allowlistedHosts = new Set(msg.allowlistedHosts);
      }
      break;
    case "extract_reader":
      handleExtractReader(msg.requestId);
      break;
  }
});

// 1. Dynamic Tor SOCKS5 proxy with proxyDNS=true (resolves .onion & prevents DNS leaks)
browser.proxy.onRequest.addListener(
  (requestInfo) => {
    if (!torProxyConfig.enabled) {
      return { type: "direct" };
    }
    if (torProxyConfig.socksPort > 0) {
      return {
        type: "socks",
        host: "127.0.0.1",
        port: torProxyConfig.socksPort,
        proxyDNS: true,
      };
    }
    if (torProxyConfig.httpPort > 0) {
      return {
        type: "http",
        host: "127.0.0.1",
        port: torProxyConfig.httpPort,
      };
    }
    // Fail closed if Tor is enabled without a valid loopback port
    return {
      type: "socks",
      host: "127.0.0.1",
      port: 1,
      proxyDNS: true,
    };
  },
  { urls: ["<all_urls>"] }
);

// 2. Oganesson Shields subresource blocker (complements Gecko Enhanced Tracking Protection)
function normalizeHost(host) {
  if (!host) return "";
  return host.toLowerCase().replace(/^www\./, "");
}

function extractHost(url) {
  try {
    return normalizeHost(new URL(url).hostname);
  } catch (_) {
    return "";
  }
}

function matchesBlockedDomain(host) {
  let candidate = host;
  while (candidate) {
    if (shieldsConfig.blockedDomains.has(candidate)) return true;
    const dot = candidate.indexOf(".");
    if (dot < 0 || dot === candidate.length - 1) return false;
    candidate = candidate.slice(dot + 1);
  }
  return false;
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (!shieldsConfig.enabled) return {};
    if (details.type === "main_frame") return {};

    const pageHost = extractHost(details.documentUrl || details.originUrl || "");
    if (pageHost && shieldsConfig.allowlistedHosts.has(pageHost)) {
      return {};
    }

    const reqHost = extractHost(details.url);
    if (!reqHost || (pageHost && reqHost === pageHost)) {
      return {};
    }

    if (matchesBlockedDomain(reqHost)) {
      try {
        port.postMessage({ type: "blocked", pageHost: pageHost, reqHost: reqHost });
      } catch (_) {}
      return { cancel: true };
    }
    return {};
  },
  { urls: ["http://*/*", "https://*/*"] },
  ["blocking"]
);

// 3. Reader Mode extraction via active tab content script
async function handleExtractReader(requestId) {
  try {
    const tabs = await browser.tabs.query({ active: true });
    if (!tabs || tabs.length === 0) {
      port.postMessage({ type: "reader_result", requestId: requestId, article: null });
      return;
    }
    const response = await browser.tabs.sendMessage(tabs[0].id, { type: "extract_reader" });
    port.postMessage({ type: "reader_result", requestId: requestId, article: response || null });
  } catch (_) {
    port.postMessage({ type: "reader_result", requestId: requestId, article: null });
  }
}

// Notify native side that the built-in extension is ready
try {
  port.postMessage({ type: "ready" });
} catch (_) {}
