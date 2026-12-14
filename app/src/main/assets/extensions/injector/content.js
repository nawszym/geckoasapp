"use strict";

// Asks the Android side for the CSS/JS that belongs to the web app this page is
// shown in. The native message delegate is bound to the GeckoSession, so the
// answer always matches the right database entry.
(async function () {
  let rules;
  try {
    rules = await browser.runtime.sendNativeMessage("browser", { url: location.href });
  } catch (error) {
    return;
  }
  if (!rules) return;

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
