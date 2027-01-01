// Messenger's desktop page plays shared reels inline, which crashes some phones' WebView. The Facebook tab (mobile
// site) plays the same reel fine, so a tap on a reel in Messenger is turned into a normal navigation to its
// facebook.com link; MainActivity then routes that to the Facebook tab.
(function () {
  if (window.__veilReels) return; window.__veilReels = 1;
  var RE = /\/(reel|reels|watch|share\/r|share\/v)(\/|\?|$)|\/videos\/\d+/i;
  var SEL = 'a[href*="/reel/"],a[href*="/reels/"],a[href*="/watch"],a[href*="/share/r/"],a[href*="/share/v/"],a[href*="/videos/"],a[href*="l.php"]';
  function resolve(a) {
    try {
      var u = new URL(a.getAttribute('href'), location.href);
      if (/^(l|lm)\.(facebook|messenger)\.com$/.test(u.hostname) && u.pathname === '/l.php') { var t = u.searchParams.get('u'); if (!t) return null; u = new URL(t); }
      if (!/(^|\.)facebook\.com$/.test(u.hostname) || !RE.test(u.pathname)) return null;
      return u.href;
    } catch (e) { return null; }
  }
  function find(t) {
    var a = t.closest && t.closest('a[href]');
    if (a) { var r = resolve(a); if (r) return r; }
    var n = t;
    for (var i = 0; i < 6 && n; i++, n = n.parentElement) {
      if (!n.querySelectorAll) continue;
      var hits = [], as = n.querySelectorAll(SEL);
      for (var j = 0; j < as.length; j++) { var r2 = resolve(as[j]); if (r2 && hits.indexOf(r2) < 0) hits.push(r2); }
      if (hits.length === 1) return hits[0];
      if (hits.length > 1) return null; // ambiguous: don't guess
    }
    return null;
  }
  document.addEventListener('click', function (e) {
    var url = find(e.target); if (!url) return;
    e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
    location.href = url;
  }, true);
})();
