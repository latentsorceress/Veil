// Hides "Get Facebook for Android" / "Open app" / "Use the app" banners and links that point at app stores.
(function () {
  if (window.__veilApp || !document.body) return;
  window.__veilApp = true;
  var TXT = /^(get (the )?(facebook|messenger)( lite)?( app)?( for android)?\b.{0,40}|open (the )?app|use (the )?app|open in (the )?app|install( app)?|not now)$/i;
  var HREF = /^(market:|intent:|fb:|fb-messenger:|https?:\/\/(play\.google\.com\/store|apps\.apple\.com|itunes\.apple\.com|app\.adjust\.com|onelink\.me))/i;
  function hide(el) {
    var n = el, txt = (el.innerText || '').trim();
    for (var i = 0; i < 6 && n.parentElement && n.parentElement !== document.body; i++) {
      var p = n.parentElement;
      if ((p.innerText || '').trim() !== txt || p.offsetHeight > 180) break;
      n = p;
    }
    n.setAttribute('data-veil-hidden', '1');
    n.style.setProperty('display', 'none', 'important');
  }
  window.__veilWatch(function (root) {
    var links = root.querySelectorAll ? Array.prototype.slice.call(root.querySelectorAll('a[href]')) : [];
    if (root.matches && root.matches('a[href]')) links.push(root);
    links.forEach(function (a) {
      if (a.hasAttribute('data-veil-hidden')) return;
      if (HREF.test(a.getAttribute('href') || '')) hide(a);
    });
    var w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), t;
    while ((t = w.nextNode())) {
      var s = t.nodeValue;
      if (!s || s.length > 60 || !TXT.test(s.trim())) continue;
      var el = t.parentElement;
      if (!el || el.closest('[data-veil-hidden]')) continue;
      // Only act on small, clickable things (banners / buttons), never body text.
      var c = el.closest('a,button,[role="button"],[role="banner"]');
      if (c && c.offsetHeight <= 180) hide(c);
    }
  });
})();
