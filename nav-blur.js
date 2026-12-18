// Top bar blur strength (0-40 px). Set in the admin panel (Site tab) and read from the Worker's /site endpoint.
// The last value is remembered so the next page already has it before the first paint.
(function(){
  var de=document.documentElement,K='znavblur';
  function set(v){v=+v;if(!isFinite(v)||v<0||v>40)v=6;de.style.setProperty('--nav-blur',Math.round(v)+'px')}
  var c=null;try{c=localStorage.getItem(K)}catch(e){}
  set(c===null||c===''?6:c);
  document.addEventListener('DOMContentLoaded',function(){
    var A=self.ZEST_CFG&&self.ZEST_CFG.API;if(!A)return;
    fetch(A+'site',{cache:'no-store'}).then(function(r){return r.json()}).then(function(j){
      if(j&&typeof j.navBlur==='number'){set(j.navBlur);try{localStorage.setItem(K,String(j.navBlur))}catch(e){}}
    }).catch(function(){});
  });
})();
