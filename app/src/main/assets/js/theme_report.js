// One line for Settings > Diagnostics: the scheme the browser asks for, the page's own theme class and background,
// and any theme flags in the page's data. Stays on the device.
(function () {
  var root = document.documentElement, cls = (root.className.match(/\S*(dark|light)\S*/gi) || []).join(' ');
  var bgs = {}, W = innerWidth, H = innerHeight;
  document.querySelectorAll('body,body *').forEach(function (e) {
    var r = e.getBoundingClientRect(); if (r.width < W * 0.9 || r.height < 40) return;
    var c = getComputedStyle(e).backgroundColor; if (c !== 'rgba(0, 0, 0, 0)') bgs[c] = (bgs[c] || 0) + 1;
  });
  var top = Object.keys(bgs).sort(function (a, b) { return bgs[b] - bgs[a]; }).slice(0, 3).join(' ');
  var flags = {}, re = /["']?\w*(?:dark_?mode|color_?scheme)\w*["']?\s*[:=]\s*["']?\w+/gi;
  document.querySelectorAll('script').forEach(function (s) {
    (s.textContent.match(re) || []).forEach(function (m) { if (Object.keys(flags).length < 8) flags[m] = 1; });
  });
  return 'asked=' + (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light') +
    ' class=' + (cls || 'none') + ' background=' + (top || 'none') + ' flags=' + (Object.keys(flags).join(', ') || 'none');
})()
