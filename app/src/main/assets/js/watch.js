// Shared by the scripts that hide things on the page: runs `scan(root)` on the whole page, then only on
// nodes that are added later (text/attribute churn such as video timers is ignored).
window.__veilWatch = window.__veilWatch || function (scan) {
  var pending = [], queued = false;
  function flush() {
    queued = false;
    var r = pending; pending = [];
    if (r.length > 200) r = [document.body];
    for (var i = 0; i < r.length; i++) { if (r[i].isConnected) scan(r[i]); }
  }
  function enqueue(n) {
    pending.push(n);
    if (!queued) {
      queued = true;
      if (window.requestIdleCallback) requestIdleCallback(flush, { timeout: 2000 }); else setTimeout(flush, 500);
    }
  }
  new MutationObserver(function (ms) {
    for (var i = 0; i < ms.length; i++) {
      var a = ms[i].addedNodes;
      for (var j = 0; j < a.length; j++) {
        var n = a[j];
        if (n.nodeType === 1) enqueue(n); else if (n.nodeType === 3 && n.parentElement) enqueue(n.parentElement);
      }
    }
  }).observe(document.documentElement, { childList: true, subtree: true });
  scan(document.body);
  setTimeout(function () { scan(document.body); }, 2500);
};
