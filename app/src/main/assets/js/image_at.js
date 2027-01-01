// Finds the picture under a long-press, even when an overlay covers it: every element stacked at the point is
// checked (<img> or CSS background), and if none is an image the largest image on screen is used.
// __X__ / __Y__ are replaced with CSS-pixel coordinates. Returns an absolute URL, or "" if there is no picture.
(function (x, y) {
  function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return null; } }
  function area(e) {
    var r = e.getBoundingClientRect();
    var w = Math.max(0, Math.min(r.right, innerWidth) - Math.max(r.left, 0));
    var h = Math.max(0, Math.min(r.bottom, innerHeight) - Math.max(r.top, 0));
    return w * h;
  }
  function src(e) {
    if (e.tagName === 'IMG') { var s = e.currentSrc || e.src; return (s && !/^data:/.test(s)) ? abs(s) : null; }
    var m = /url\(["']?([^"')]+)["']?\)/.exec(getComputedStyle(e).backgroundImage || ''); return m ? abs(m[1]) : null;
  }
  var best = null, ba = 0;
  var stack = document.elementsFromPoint ? document.elementsFromPoint(x, y) : [];
  for (var i = 0; i < stack.length; i++) { var s = src(stack[i]); if (s) { var a = area(stack[i]); if (a > ba) { ba = a; best = s; } } }
  if (!best) {
    var imgs = document.querySelectorAll('img');
    for (var j = 0; j < imgs.length; j++) { var s2 = src(imgs[j]); if (!s2) continue; var a2 = area(imgs[j]); if (a2 > ba && a2 > 20000) { ba = a2; best = s2; } }
  }
  return best || '';
})(__X__, __Y__)
