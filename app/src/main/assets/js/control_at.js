// True when a press lands on a control (reaction, like, comment, menu, link) that does not wrap a big picture.
// Long-press there belongs to the page (e.g. the reaction picker), so the app must not touch it.
// __X__ / __Y__ are replaced with CSS-pixel coordinates.
(function(x,y){
  var el=document.elementFromPoint(x,y); if(!el||!el.closest) return false;
  var c=el.closest("button,[role=button],[role=menuitem],a[href],input,select,textarea,summary"); if(!c) return false;
  function big(e){var r=e.getBoundingClientRect(); return r.width>=160&&r.height>=100;}
  function pic(e){return e.tagName==="IMG"||/url\(/.test(getComputedStyle(e).backgroundImage||"");}
  var l=[c].concat([].slice.call(c.querySelectorAll("*")));
  for(var i=0;i<l.length;i++){ if(pic(l[i])&&big(l[i])) return false; }
  return true;
})(__X__,__Y__)
