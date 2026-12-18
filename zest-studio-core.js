/* Project Zest Studio core: deterministic, browser-safe helpers. */
export const STUDIO_VERSION = 217;
export const DEFAULT_WORKFLOWS = Object.freeze([
  {id:'weekly-review',name:'Weekly workspace review',trigger:'manual',action:'report',enabled:true,description:'Create a local summary of recent Studio activity.'},
  {id:'daily-reminder',name:'Daily check-in',trigger:'daily',action:'reminder',enabled:false,description:'Show a local reminder once per day while this browser is open.'}
]);
export const PLUGINS = Object.freeze([
  {id:'quick-notes',name:'Quick Notes',description:'Create and search notes stored only in this browser.',permissions:['local-notes'],enabledByDefault:false},
  {id:'focus-mode',name:'Focus Mode',description:'Temporarily reduce visual distractions.',permissions:['appearance'],enabledByDefault:false},
  {id:'usage-report',name:'Usage Report',description:'Read Studio usage counters and show a local report.',permissions:['usage-read'],enabledByDefault:false}
]);
export function safeParse(value,fallback){try{return JSON.parse(value)??fallback}catch{return fallback}}
export function validateBackup(data){
  if(!data||typeof data!=='object'||data.schema!=='zest-studio-backup-v1'||!data.settings||typeof data.settings!=='object')return {ok:false,error:'Unsupported or invalid backup format.'};
  const allowed=['zestStudioAccent','zestStudioTheme','zestStudioDensity','zlite','zContrast','zFont','zMotion'];
  const settings={}; for(const key of allowed){const v=data.settings[key];if(typeof v==='string'&&v.length<=80)settings[key]=v;}
  return {ok:true,settings};
}

export function validateWorkspace(data){
  if(!data||typeof data!=='object'||data.schema!=='zest-studio-sync-v1'||!data.data||typeof data.data!=='object')return {ok:false,error:'Invalid workspace backup.'};
  const d=data.data;
  if(!Array.isArray(d.events)||!Array.isArray(d.workflows)||!Array.isArray(d.notes))return {ok:false,error:'Workspace backup is missing required collections.'};
  const events=d.events.slice(-500).filter(e=>e&&typeof e.type==='string').map(e=>({type:e.type.slice(0,60),detail:typeof e.detail==='string'?e.detail.slice(0,120):'',at:typeof e.at==='string'?e.at:''}));
  const workflows=d.workflows.slice(0,30).filter(w=>w&&typeof w.id==='string'&&typeof w.name==='string').map(w=>({id:w.id.slice(0,60),name:w.name.slice(0,80),trigger:typeof w.trigger==='string'?w.trigger.slice(0,30):'manual',action:typeof w.action==='string'?w.action.slice(0,30):'report',enabled:w.enabled===true,description:typeof w.description==='string'?w.description.slice(0,200):''}));
  const notes=d.notes.slice(-100).filter(n=>n&&typeof n.title==='string'&&typeof n.body==='string').map(n=>({title:n.title.slice(0,80),body:n.body.slice(0,2000),at:typeof n.at==='string'?n.at:''}));
  const plugins={};for(const p of PLUGINS)plugins[p.id]=d.plugins?.[p.id]===true;
  const permissions={};for(const p of PLUGINS)permissions[p.id]=plugins[p.id]?p.permissions:[];
  const aiEndpoint=typeof d.aiEndpoint==='string'&&/^https:\/\//i.test(d.aiEndpoint)?d.aiEndpoint.slice(0,500):'';
  return {ok:true,data:{events,workflows,notes,plugins,permissions,errors:Array.isArray(d.errors)?d.errors.slice(-50).filter(e=>e&&typeof e.message==='string').map(e=>({message:e.message.slice(0,180),at:typeof e.at==='string'?e.at:''})):[],lastDaily:typeof d.lastDaily==='string'&&/^\d{4}-\d{2}-\d{2}$/.test(d.lastDaily)?d.lastDaily:'',aiEndpoint,accent:typeof d.accent==='string'&&/^#[0-9a-f]{6}$/i.test(d.accent)?d.accent:'#7898ff',theme:['system','dark','light'].includes(d.theme)?d.theme:'system',density:d.density==='compact'?'compact':'comfortable'}};
}

export function summarizeEvents(events){const counts={};for(const e of Array.isArray(events)?events:[]){if(!e||typeof e.type!=='string')continue;counts[e.type]=(counts[e.type]||0)+1;}return counts}
export function matchCommands(query,items){const q=String(query||'').trim().toLowerCase();if(!q)return items;return items.filter(x=>(x.name+' '+(x.description||'')+' '+(x.tags||[]).join(' ')).toLowerCase().includes(q))}
