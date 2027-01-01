// Tell the page this device can't decode VP9 / AV1 / HEVC, so Facebook and Messenger serve H.264 instead.
(function () {
  if (window.__veilH264) return; window.__veilH264 = 1;
  var bad = /(vp0?9|av01|av1|hev1|hvc1|hevc)/i;
  try {
    var ms = window.MediaSource || window.ManagedMediaSource;
    if (ms && ms.isTypeSupported) { var o = ms.isTypeSupported.bind(ms); ms.isTypeSupported = function (t) { return bad.test(t || '') ? false : o(t); }; }
  } catch (e) {}
  try {
    var p = HTMLMediaElement.prototype, c = p.canPlayType;
    p.canPlayType = function (t) { return bad.test(t || '') ? '' : c.call(this, t); };
  } catch (e) {}
  try {
    var mc = navigator.mediaCapabilities;
    if (mc && mc.decodingInfo) {
      var d = mc.decodingInfo.bind(mc);
      mc.decodingInfo = function (cfg) {
        if (bad.test(JSON.stringify(cfg || {}))) return Promise.resolve({ supported: false, smooth: false, powerEfficient: false });
        return d(cfg);
      };
    }
  } catch (e) {}
})();
