// Local feature switches for controlled rollouts and instant client-side kill switches.
// Defaults are conservative; overrides are local to this browser and never sent to the server.
(()=>{
  const defaults=Object.freeze({adaptiveLite:true,predictivePrefetch:true,chatVirtualization:true});
  const KEY='zest-feature-flags';
  const read=()=>{try{const x=JSON.parse(localStorage.getItem(KEY)||'{}');return x&&typeof x==='object'?x:{}}catch(_){return {}}};
  const values=()=>({...defaults,...read()});
  const api={defaults,all:values,is(name){const v=values();return Object.prototype.hasOwnProperty.call(defaults,name)?v[name]!==false:false},set(name,on){if(!Object.prototype.hasOwnProperty.call(defaults,name))return false;const v=read();v[name]=!!on;try{localStorage.setItem(KEY,JSON.stringify(v));dispatchEvent(new CustomEvent('zfeaturechange',{detail:{name,enabled:!!on}}));return true}catch(_){return false}},reset(name){const v=read();if(name){if(!Object.prototype.hasOwnProperty.call(defaults,name))return false;delete v[name]}else for(const k of Object.keys(v))delete v[k];try{localStorage.setItem(KEY,JSON.stringify(v));return true}catch(_){return false}}};
  window.ZestFlags=api;
})();
