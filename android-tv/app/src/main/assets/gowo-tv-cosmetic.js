((selector) => {
  if (!document.documentElement || window.__gowoTvCosmetics) return;
  window.__gowoTvCosmetics = true;
  const installed = new WeakSet();

  function install(doc) {
    if (!doc || !doc.defaultView || installed.has(doc)) return;
    const origin = doc.defaultView.origin || doc.location.origin;
    if (!/^https:\/\/([a-z0-9-]+\.)*gowo\.io$/i.test(origin)) return;
    installed.add(doc);

    const view = doc.defaultView;
    try {
      // A constructed sheet works on pages that prohibit inline style elements.
      const sheet = new view.CSSStyleSheet();
      sheet.replaceSync(selector + "{display:none!important}");
      doc.adoptedStyleSheets = [...doc.adoptedStyleSheets, sheet];
    } catch {
      installLegacyFilter(doc);
    }

    function installFrame(frame) {
      // The browser returns null for a frame from another origin.
      install(frame.contentDocument);
    }
    doc.addEventListener("load", (event) => {
      if (event.target.localName === "iframe") installFrame(event.target);
    }, true);
    for (const frame of doc.querySelectorAll("iframe")) installFrame(frame);
  }

  function installLegacyFilter(doc) {
    const original = new Map();
    function update() {
      const current = new Set(doc.querySelectorAll(selector));
      for (const [element, display] of original) {
        if (current.has(element)) continue;
        if (element.style.display === "none" && element.style.getPropertyPriority("display") === "important") {
          element.style.setProperty("display", display.value, display.priority);
        }
        original.delete(element);
      }
      for (const element of current) {
        if (!original.has(element)) {
          original.set(element, {
            value: element.style.getPropertyValue("display"),
            priority: element.style.getPropertyPriority("display"),
          });
        }
        if (element.style.display !== "none" || element.style.getPropertyPriority("display") !== "important") {
          element.style.setProperty("display", "none", "important");
        }
      }
    }
    let pending = false;
    const observer = new doc.defaultView.MutationObserver((mutations) => {
      if (pending || !mutations.some((change) => change.attributeName !== "style" || original.has(change.target))) return;
      pending = true;
      doc.defaultView.requestAnimationFrame(() => {
        pending = false;
        update();
      });
    });
    observer.observe(doc.documentElement, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ["id", "class", "style"],
    });
    update();
  }

  install(document);
})(__GOWO_SELECTOR__);
