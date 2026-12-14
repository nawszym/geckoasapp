"use strict";

// Asks the Android side for the zoom level and CSS/JS that belong to the web app
// this page is shown in, and keeps a native port open for live zoom updates.
(async function () {
  function applyZoom(percent) {
    const root = document.documentElement;
    if (!root) return;
    if (typeof percent !== "number" || !Number.isFinite(percent) || percent === 100) {
      root.style.zoom = "";
    } else {
      const clamped = Math.max(50, Math.min(200, percent));
      root.style.zoom = String(clamped / 100);
    }
  }

  try {
    const port = browser.runtime.connectNative("browser");
    port.onMessage.addListener((message) => {
      if (message && typeof message.zoom === "number") {
        applyZoom(message.zoom);
      }
    });
  } catch (error) {
    // Live zoom updates unavailable; initial zoom still applies below.
  }

  let rules;
  try {
    rules = await browser.runtime.sendNativeMessage("browser", { url: location.href });
  } catch (error) {
    return;
  }
  if (!rules) return;

  if (typeof rules.zoom === "number") {
    applyZoom(rules.zoom);
  }

  if (typeof rules.css === "string" && rules.css.trim()) {
    const style = document.createElement("style");
    style.setAttribute("data-anyweb", "css");
    style.textContent = rules.css;
    (document.head || document.documentElement).appendChild(style);
  }

  if (typeof rules.js === "string" && rules.js.trim()) {
    try {
      // Runs in the content-script sandbox, the same world as a user script.
      (0, eval)(rules.js);
    } catch (error) {
      console.error("GeckoAsApp custom JavaScript failed", error);
    }
  }
})();
