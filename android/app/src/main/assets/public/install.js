/* Install page effects: smooth FAQ dropdown + scroll-in reveal. Safe to remove; the page still works without it. */
(function(){
  /* "Last updated": the date is stamped by tools/build.py --bump (only when this page changed); shown in the visitor's language */
  var up=document.getElementById('updated');
  function when(){if(!up)return;var d=new Date(up.getAttribute('datetime')+'T12:00:00');if(isNaN(d))return;try{up.textContent=d.toLocaleDateString(document.documentElement.lang||'en',{year:'numeric',month:'long',day:'numeric'})}catch(e){}}
  when();document.addEventListener('zlang',when);
  // printing / saving as PDF: open every FAQ answer, then put them back the way they were
  var was=[];
  addEventListener('beforeprint',function(){was=[].slice.call(document.querySelectorAll('details')).map(function(d){var o=d.open;d.open=true;return o})});
  addEventListener('afterprint',function(){[].slice.call(document.querySelectorAll('details')).forEach(function(d,i){d.open=was[i]})});
  var reduce=window.matchMedia&&matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* smooth open/close for each <details> */
  document.querySelectorAll('#install .ig-faq details').forEach(function(d){
    var s=d.querySelector('summary'),a=d.querySelector('.ig-a'),busy=false;
    s.addEventListener('click',function(e){
      e.preventDefault();
      if(busy||!a||reduce||!a.animate){d.open=!d.open;return}
      busy=true;
      var opts={duration:300,easing:'cubic-bezier(.2,.8,.2,1)'},h,an;
      if(!d.open){
        d.open=true;h=a.offsetHeight;
        an=a.animate({height:['0px',h+'px'],opacity:[0,1]},opts);
        an.onfinish=an.oncancel=function(){busy=false};
      }else{
        h=a.offsetHeight;
        an=a.animate({height:[h+'px','0px'],opacity:[1,0]},opts);
        an.onfinish=function(){d.open=false;busy=false};
        an.oncancel=function(){busy=false};
      }
    });
  });

  /* fade-up reveal as items scroll into view */
  var els=[].slice.call(document.querySelectorAll('#install .rv'));
  function show(el,i){
    el.style.setProperty('--d',(i%4)*0.07+'s');
    el.classList.add('in');
    setTimeout(function(){el.style.removeProperty('--d')},1000);
  }
  if(!('IntersectionObserver' in window)||reduce){els.forEach(function(el){el.classList.add('in')});return}
  var n=0,io=new IntersectionObserver(function(list){
    list.forEach(function(en){if(en.isIntersecting){show(en.target,n++);io.unobserve(en.target)}});
  },{threshold:.12,rootMargin:'0px 0px -6% 0px'});
  els.forEach(function(el){io.observe(el)});
  setTimeout(function(){els.forEach(function(el){el.classList.add('in')})},3000); /* safety net */
})();
