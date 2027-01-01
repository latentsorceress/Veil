// Tap a picture to see only the picture. Large images (not avatars, icons or video) are intercepted in the capture
// phase, before Facebook's / Messenger's photo viewer opens, and handed to the app as a veilimg:// navigation
// (no JS bridge). Reel/video links and external link previews are left alone.
(function () {
  if (window.__veilTap || !document.body || document.body.hasAttribute('data-veilviewer')) return;
  window.__veilTap = true;
  var MEDIA = /\/(reel|reels|watch|videos)(\/|\?|$)|\/share\/[rv]\/|l\.php/i;
  function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return null; } }
  function src(e) {
    if (e.tagName === 'IMG') { var s = e.currentSrc || e.src; return (s && !/^data:/.test(s)) ? abs(s) : null; }
    var m = /url\(["']?([^"')]+)["']?\)/.exec(getComputedStyle(e).backgroundImage || ''); return m ? abs(m[1]) : null;
  }
  function cls(e) { var c = e.className; return String((c && c.baseVal !== undefined) ? c.baseVal : (c || '')); }
  function external(a) {
    try { var u = new URL(a.getAttribute('href'), location.href); return !/(^|\.)(facebook|messenger)\.com$/.test(u.hostname); }
    catch (e) { return false; }
  }
  document.addEventListener('click', function (e) {
    if (e.defaultPrevented) return;
    var t = e.target; if (!t || !t.closest || !document.elementsFromPoint) return;
    if (t.closest('button,[role=button],input,textarea,select,[contenteditable=true],video')) return;
    var stack = document.elementsFromPoint(e.clientX, e.clientY), best = null, bestEl = null, ba = 0;
    for (var i = 0; i < stack.length; i++) {
      var el = stack[i];
      if (el.tagName === 'VIDEO' || /video/i.test(cls(el))) return;      // let videos play normally
      var s = src(el); if (!s) continue;
      var r = el.getBoundingClientRect();
      if (r.width < 160 || r.height < 100) continue;                     // avatars, icons, reactions
      var a = r.width * r.height; if (a > ba) { ba = a; best = s; bestEl = el; }
    }
    if (!best) return;
    var link = bestEl.closest('a[href]') || t.closest('a[href]');
    if (link) {
      var h = link.getAttribute('href') || '';
      if (MEDIA.test(h) || external(link)) return;                       // reels / videos / outside links keep their normal behaviour
      if (!link.contains(bestEl) && !bestEl.contains(link)) return;      // a different link was tapped
    }
    e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
    location.href = 'veilimg://view?u=' + encodeURIComponent(best);
  }, true);
})();
