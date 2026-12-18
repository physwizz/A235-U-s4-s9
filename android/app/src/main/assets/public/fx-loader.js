// Load visual enhancements after the main content has parsed and the browser is idle.
// Core navigation, content and chat do not depend on this file.
(function(){
  var loaded = false;
  function load(){
    if(loaded) return;
    loaded = true;
    var s = document.createElement('script');
    s.src = 'fx.js?v=223';
    s.async = true;
    s.onerror = function(){ loaded = false; };
    document.head.appendChild(s);
  }
  if ('requestIdleCallback' in window) requestIdleCallback(load, {timeout: 1200});
  else window.addEventListener('load', function(){ setTimeout(load, 250); }, {once:true});
})();
