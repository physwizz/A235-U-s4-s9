// Attach the full stylesheet after the critical first-paint rules have been parsed.
(function(){
  var l=document.createElement('link');
  l.rel='stylesheet';
  l.href='style.css?v=289';
  document.head.appendChild(l);
})();
