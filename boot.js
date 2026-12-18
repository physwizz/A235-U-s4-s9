// Runs in <head> before the first paint, so Arabic/Persian visitors do not see the page flip from LTR,
// and light-theme visitors do not see a dark flash. lang.js (end of body) still does the real work afterwards.
(function(){
  var d=document.documentElement;d.classList.add('js');
  try{var q=new URLSearchParams(location.search).get('lang');if(q&&/^(en|ar|de|es|fa|hi|id|pt|vi)$/.test(q))localStorage.setItem('zlang',q)}catch(e){}
  try{var l=localStorage.getItem('zlang');if(l&&/^[a-z]{2,3}$/.test(l)){d.lang=l;d.dir=(l==='ar'||l==='fa')?'rtl':'ltr'}}catch(e){}
  // non-English visitor: start downloading the dictionary right now and keep the page hidden until lang.js has applied it
  // (otherwise the English text shows first and then jumps). A 700 ms safety timer always lifts it.
  try{if(d.lang&&d.lang!=='en'&&/^[a-z]{2,3}$/.test(d.lang)){
    var cs=document.currentScript,v=cs&&cs.src.match(/[?&]v=(\d+)/),k=document.createElement('link');
    k.rel='preload';k.as='fetch';k.crossOrigin='anonymous';k.href='i18n/'+d.lang+'.json'+(v?'?v='+v[1]:'');
    document.head.appendChild(k);
    d.classList.add('zl-wait');setTimeout(function(){d.classList.remove('zl-wait')},700);
  }}catch(e){}
  // one look only: dark + blue (themes and accent colours were removed)
  d.dataset.color='blue';d.dataset.theme='dark';d.style.colorScheme='dark';
})();
