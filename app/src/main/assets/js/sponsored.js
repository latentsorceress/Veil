// First-party feed ads are ordinary posts in the same page/JSON as everything else, so they can't be
// blocked by URL. Instead this hides any post whose label reads "Sponsored" / "Paid partnership".
// Heuristic and English-only; Facebook's markup is obfuscated and changes, so expect to tune it.
(function () {
  if (window.__veilAds || !document.body) return;
  window.__veilAds = true;
  var LABEL = /^(sponsored|paid partnership)$/i;
  function container(el) {
    var c = el.closest('[role="article"],[data-pagelet^="FeedUnit"],article,[data-ft]');
    if (c) return c;
    var n = el;
    for (var i = 0; i < 14 && n.parentElement; i++) {
      n = n.parentElement;
      var p = n.parentElement;
      if (p && p.children.length >= 3 && n.offsetHeight >= 200) return n;
    }
    return null;
  }
  window.__veilWatch(function (root) {
    var w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), t;
    while ((t = w.nextNode())) {
      var s = t.nodeValue;
      if (!s || s.length > 24 || !LABEL.test(s.trim())) continue;
      var el = t.parentElement;
      if (!el || el.closest('[data-veil-hidden]')) continue;
      var c = container(el);
      if (c) { c.setAttribute('data-veil-hidden', '1'); c.style.setProperty('display', 'none', 'important'); }
    }
  });
})();
