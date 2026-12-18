// admin panel languages. Shares the saved choice with the public site (localStorage "zlang"); Arabic if nothing is saved.
// Arabic and English are built in (rows are [ar, en]). The other 8 languages are loaded on demand from
// i18n/admin/<lang>.json the first time they are chosen; until then (or if the load fails) English is shown.
(function(){
const LANGS=['ar','en','id','fa','de','vi','hi','es','pt','zh'];
const VQ=(((document.currentScript&&document.currentScript.src)||'').match(/\?v=\d+/)||[''])[0];
const D={
title:["لوحة الإدارة — Project Zest","Admin Panel — Project Zest"],
panel:["لوحة الإدارة","Admin Panel"],
skip:["تخطَّ إلى المحتوى","Skip to content"],
language:["اللغة","Language"],
back_top:["ارجع لفوق","Back to top"],
login_h:["تسجيل الدخول","Sign in"],
pw:["كلمة المرور","Password"],
enter:["دخول","Log in"],
tabs_aria:["أقسام لوحة الإدارة","Admin panel sections"],
tab_home:["الرئيسية","Home"],
tab_releases:["الإصدارات","Releases"],
tab_publish:["النشر والإشعارات","Publishing & alerts"],
tab_sugs:["الاقتراحات","Suggestions"],
tab_projects:["مشاريع المجتمع","Community Projects"],
tab_site:["إعدادات الموقع","Site settings"],
tab_team:["الفريق","Team"],
tab_theme:["المظهر","Appearance"],
tab_tools:["النسخ والسجل","Backups & log"],
logout:["خروج","Log out"],
logout_all:["خروج من كل الأجهزة","Log out everywhere"],
overview:["نظرة عامة","Overview"],
loading:["جارٍ التحميل…","Loading…"],
new_release_btn:["إصدار جديد","New release"],
publish_btn_short:["نشر / إشعار","Publish / notify"],
new_release:["إصدار جديد","New release"],
f_name:["اسم الإصدار","Release name"],
f_name_ph:["مثال: ProjectZesT 5.6.5","Example: ProjectZesT 5.6.5"],
f_info:["وصف قصير","Short description"],
f_info_ph:["مثال: Android 15 • Stable","Example: Android 15 • Stable"],
f_url:["رابط التحميل (https)","Download link (https)"],
f_log:["الـ Changelog","Changelog"],
f_log_ph:["New:\n- أنيميشن جديد\nFixed:\n- إصلاح البلوتوث\nKnown issues:\n- ...\nFirmware base: A235F...","New:\n- New animation\nFixed:\n- Bluetooth fix\nKnown issues:\n- ...\nFirmware base: A235F..."],
notify_chk:["ابعت إشعار للمشتركين بعد النشر","Notify subscribers after publishing"],
publish:["نشر","Publish"],
save_edit:["حفظ التعديل","Save changes"],
cancel_edit:["إلغاء التعديل","Cancel editing"],
push_h:["إشعار بآخر إصدار","Latest release alert"],
push_p:["يبعت إشعار لكل مشتركي الموقع.","Sends an alert to every site subscriber."],
push_btn:["ابعت إشعار بآخر إصدار","Send latest release alert"],
tg_h:["تيليجرام","Telegram"],
tg_set:["ربط تيليجرام","Connect Telegram"],
tg_test:["اختبار تيليجرام","Test Telegram"],
light:["فاتح","Light"],
dark:["داكن","Dark"],
auto:["تلقائي","Auto"],
color_h:["لون الموقع","Site color"],
c_teal:["تركواز","Teal"],
c_blue:["أزرق","Blue"],
c_purple:["بنفسجي","Purple"],
c_green:["أخضر","Green"],
c_red:["أحمر","Red"],
c_orange:["برتقالي","Orange"],
c_gray:["رمادي","Gray"],
c_rom:["خلفية الروم","ROM wallpaper"],
c_gold:["ذهبي","Gold"],
amoled:["أسود AMOLED","AMOLED black"],
blur:["تأثير الضبابية","Blur effects"],
anim:["الأنيميشن","Animations"],
trans:["انتقالات الصفحات","Page transitions"],
full:["ملء الشاشة","Full screen"],
stats:["الإصدارات: {r} • التحميلات: {d} • مشتركين الإشعارات: {s} • تيليجرام: {tg}","Releases: {r} • Downloads: {d} • Alert subscribers: {s} • Telegram: {tg}"],
tg_on:["متوصل ✅","connected ✅"],
tg_off:["مش متوصل","not connected"],
no_releases:["لسه مفيش إصدارات. انشر أول واحد من الفورم اللي فوق.","No releases yet. Publish the first one with the form above."],
edit:["تعديل","Edit"],
del:["حذف","Delete"],
confirm_delete:["تحذف «{name}»؟","Delete “{name}”?"],
deleted:["اتحذف","Deleted"],
no_sugs:["مفيش اقتراحات.","No suggestions."],
no_name:["بدون اسم","No name"],
edit_title:["تعديل: {name}","Editing: {name}"],
sending:["جارٍ الإرسال… {n}","Sending… {n}"],
sent:["اتبعت الإشعار لـ {n} مشترك","Alert sent to {n} subscribers"],
sent_gone:["اتبعت الإشعار لـ {n} مشترك (واتشال {g} اشتراك منتهي)","Alert sent to {n} subscribers ({g} expired subscriptions removed)"],
saved:["اتحفظ","Saved"],
published:["اتنشر","Published"],
confirm_push:["تبعت إشعار لكل المشتركين دلوقتي؟","Send an alert to all subscribers now?"],
tg_ready:["البوت @{bot} جاهز. افتحه في تيليجرام وابعتله /start خلال 10 دقايق.","Bot @{bot} is ready. Open it in Telegram and send /start within 10 minutes."],
tg_sent:["اتبعتت رسالة اختبار على تيليجرام ✅","Test message sent on Telegram ✅"],
tg_not:["مش متوصل: اضغط «ربط تيليجرام» وابعت /start للبوت.","Not connected: press “Connect Telegram” and send /start to the bot."],
bad_pw:["كلمة المرور غلط","Wrong password"],
no_admin_pw:["الـ Worker (zestest) ناقصه كلمة سر الأدمن: ضيف Secret اسمه ADMIN_PASSWORD عليه","The Worker (zestest) has no admin password: add a secret named ADMIN_PASSWORD to it"],
too_many:["محاولات كتير غلط. استنى 15 دقيقة.","Too many failed attempts. Wait 15 minutes."],
name_required:["اكتب اسم الإصدار","Enter the release name"],
need_https:["رابط التحميل لازم يبدأ بـ https://","The download link must start with https://"],
retry:["حصل خطأ، جرّب تاني","Something went wrong, try again"],
err:["حصل خطأ","Something went wrong"],
err_status:["حصل خطأ ({s})","Something went wrong ({s})"],
login_first:["سجّل دخول الأول","Log in first"],
load_fail:["تعذر تحميل البيانات ({s})","Could not load data ({s})"],
pick_aria:["إصدار للنسخ","Release to copy"],
dash:["إجمالي التحميلات: {d} • المشتركين: {s}","Total downloads: {d} • Subscribers: {s}"],
dash_top:["الأكثر تحميلًا: {name}","Most downloaded: {name}"],
update_first:["حدّث الإحصائيات الأول","Refresh the statistics first"],
confirm_replace:["هيتم استبدال المكتوب في الفورم. تكمل؟","The text in the form will be replaced. Continue?"],
copied_as_new:["اتنسخ كإصدار جديد. غيّر الاسم والرابط قبل النشر.","Copied as a new release. Change the name and link before publishing."],
name_first:["اكتب اسم الإصدار الأول","Enter the release name first"],
post_new:["الجديد:","What’s new:"],
post_dl:["التحميل:","Download:"],
copied:["اتنسخ ✅","Copied ✅"],
bad_backup:["ملف النسخة مش صالح","The backup file is not valid"],
nothing_restore:["مفيش حاجة محتاجة ترجع","Nothing needs restoring"],
confirm_restore:["هيرجع {a} إصدار ناقص، ويتكتب فوق {b} إصدار موجود. هتنزل نسخة من الوضع الحالي الأول. تكمل؟","Missing releases to restore: {a}. Existing releases to overwrite: {b}. A backup of the current state downloads first. Continue?"],
restore_stopped:["الاسترجاع وقف ({s})","Restore stopped ({s})"],
restoring:["جارٍ الاسترجاع… {d}/{total}","Restoring… {d}/{total}"],
restore_done:["تم الاسترجاع. حدّث الصفحة عشان القايمة تتحدث.","Restore complete. Reload the page to update the list."],
restore_partial:["{msg} — اتنفذ {d} من {total}","{msg} — {d} of {total} done"],
downloads_h:["التحميلات","Downloads"],
refresh:["تحديث","Refresh"],
copy_old_h:["نسخ إصدار قديم","Copy an old release"],
copy_old_p:["يملّا الفورم ببيانات إصدار سابق عشان تعمل نسخة جديدة منه.","Fills the form with an earlier release so you can make a new one from it."],
copy_to_form:["نسخ للفورم","Copy to form"],
quick_h:["بوست سريع من فورم الإصدار","Quick post from the release form"],
quick_p:["بيستخدم الاسم والوصف والرابط المكتوبين في صفحة «الإصدارات».","Uses the name, description and link typed on the “Releases” page."],
preview_post:["معاينة البوست","Preview post"],
copy_post:["نسخ البوست","Copy post"],
export_h:["تصدير","Export"],
sugs_csv:["اقتراحات CSV","Suggestions CSV"],
backup_h:["نسخة احتياطية","Backup"],
backup_p:["إصدارات واقتراحات. الاسترجاع للإصدارات بس.","Releases and suggestions. Only releases can be restored."],
dl_backup:["تنزيل نسخة","Download backup"],
restore_backup:["استرجاع نسخة","Restore backup"],
restore_item:["رجّع {name}","Restore {name}"],
restore_fail:["تعذر الاسترجاع ({s})","Could not restore ({s})"],
restored:["رجع ✅","Restored ✅"],
trash_empty:["السلة فاضية","The trash is empty"],
trash_h:["سلة المحذوفات","Trash"],
trash_p:["الإصدار المحذوف بيتحفظ 30 يوم.","Deleted releases are kept for 30 days."],
show_trash:["عرض السلة","Show trash"],
confirm_type:["للتأكيد اكتب اسم الإصدار:\n{name}","Type the release name to confirm:\n{name}"],
delete_cancelled:["الحذف اتلغى","Deletion cancelled"],
maint:["وضع الصيانة","Maintenance mode"],
no_selected:["مفيش إصدار مختار","No release selected"],
edit_then_publish:["عدّل الرسالة براحتك وبعدين انشر","Edit the message as you like, then publish"],
saved_ok:["اتحفظ ✅","Saved ✅"],
confirm_announce:["تبعت الإشعار ده لكل المشتركين؟","Send this alert to all subscribers?"],
sent_to:["اتبعت لـ {n}","Sent to {n}"],
prepare_first:["دوس «جهّز الرسالة» الأول","Press “Prepare message” first"],
confirm_publish:["تنشر الرسالة دي في القناة؟","Publish this message to the channel?"],
published_ok:["اتنشر ✅","Published ✅"],
publish_fail:["ماتنشرش: {e}","Not published: {e}"],
unknown_reason:["سبب غير معروف","unknown reason"],
no_channel:["اسم القناة مش محفوظ","the channel name is not saved"],
no_token:["TG_TOKEN ناقص","TG_TOKEN is missing"],
empty_msg:["الرسالة فاضية","the message is empty"],
no_data:["مفيش بيانات","No data"],
site_h:["الموقع","Website"],
banner_label:["نص الإعلان (فاضي = مخفي)","Banner text (empty = hidden)"],
channel_label:["قناة تيليجرام","Telegram channel"],
save:["حفظ","Save"],
links_h:["فحص لينكات التحميل","Check download links"],
check_links:["فحص اللينكات","Check links"],
no_response:["مفيش رد","no response"],
channel_pub_h:["نشر إصدار في القناة","Publish a release to the channel"],
image_auto:["الصورة بتتضاف تلقائي (post-cover.jpg).","The image is added automatically (post-cover.jpg)."],
release_label:["الإصدار","Release"],
tpl_label:["القالب (بيتحفظ على جهازك)","Template (saved on your device)"],
tpl_reset:["القالب الأصلي","Original template"],
prepare:["جهّز الرسالة","Prepare message"],
msg_label:["الرسالة: **عريض** • > مربع اقتباس • [كلام](رابط)","Message: **bold** • > quote box • [text](link)"],
announce_h:["إشعار مخصص","Custom alert"],
announce_label:["نص الإشعار (80 حرف)","Alert text (80 characters)"],
send:["إرسال","Send"],
log_h:["سجل العمليات","Activity log"],
show_log:["عرض آخر العمليات","Show recent activity"],
log_site:["تعديل إعدادات الموقع","Site settings changed"],
log_announce:["إشعار مخصص: ","Custom alert: "],
log_publish:["نشر في القناة: ","Posted to channel: "],
log_member:["عضو جديد: ","New member: "],
log_delmember:["حذف عضو","Member removed"],
remove:["احذف","Remove"],
no_members:["مفيش أعضاء لسه.","No members yet."],
member_required:["اكتب اسم العضو","Enter the member’s name"],
copy_member_pw:["انسخ كلمة مرور العضو دلوقتي، مش هتظهر تاني:","Copy the member’s password now, it will not be shown again:"],
members_h:["أعضاء الفريق","Team members"],
members_p:["العضو يقدر يضيف ويعدّل الإصدارات ويبعت إشعار ويقرا الاقتراحات بس.","Members can only add and edit releases, send release alerts and read suggestions."],
add_member_h:["إضافة عضو","Add a member"],
member_label:["اسم عضو جديد","New member’s name"],
member_role:["دور العضو","Member role"],
role_editor:["محرر — إضافة وتعديل الإصدارات","Editor — create and edit releases"],
role_viewer:["مشاهد — قراءة فقط","Viewer — read only"],
add:["إضافة","Add"],
f_sha:["SHA-256 للملف (اختياري)","File SHA-256 (optional)"],
f_size:["حجم الملف بالـ MB (اختياري)","File size in MB (optional)"],
bad_sha:["الـ SHA-256 لازم يكون 64 حرف (أرقام و a-f)","SHA-256 must be 64 characters (0-9, a-f)"],
otp_label:["رمز التحقق (2FA)","Verification code (2FA)"],
otp_needed:["اكتب رمز التحقق من تطبيق المصادقة","Enter the code from your authenticator app"],
bad_otp:["رمز التحقق غير صحيح","The code is not correct"],
tfa_h:["التحقق بخطوتين (2FA)","Two-step verification (2FA)"],
tfa_p:["بيطلب رمز من تطبيق مصادقة (زي Google Authenticator) عند الدخول بكلمة السر. مش بيأثر على أعضاء الفريق.","Asks for a code from an authenticator app (like Google Authenticator) when you sign in with the password. Team members are not affected."],
tfa_on:["التحقق بخطوتين: شغّال ✅","Two-step verification: on ✅"],
tfa_off:["التحقق بخطوتين: مقفول","Two-step verification: off"],
tfa_start:["تفعيل","Turn on"],
tfa_secret:["ضيف المفتاح ده في تطبيق المصادقة (إدخال يدوي) وبعدها اكتب أول رمز:","Add this key in your authenticator app (manual entry), then type the first code:"],
tfa_code:["الرمز (6 أرقام)","Code (6 digits)"],
tfa_confirm:["تأكيد","Confirm"],
tfa_disable:["إيقاف","Turn off"],
tfa_done:["اتفعّل التحقق بخطوتين","Two-step verification is on"],
tfa_gone:["اتقفل التحقق بخطوتين","Two-step verification is off"],
tfa_bc_h:["أكواد الطوارئ (كل كود يُستخدم مرة واحدة). احفظها في مكان آمن، مش هتظهر تاني:","Backup codes (each works once). Save them somewhere safe, they are not shown again:"],
tfa_bc_new:["أكواد طوارئ جديدة","New backup codes"],
reauth:["أعد إدخال كلمة السر لتأكيد العملية","Type your password again to confirm"],
reauth_bad:["كلمة السر غير صحيحة","Wrong password"],
last_login:["آخر دخول ناجح: {ok} · آخر محاولة فاشلة: {fail}","Last successful login: {ok} · last failed attempt: {fail}"],
never:["لا يوجد","none"]
};
const X={}; // extra languages once loaded: X.de={key:text}
let l='ar';try{const s=localStorage.getItem('zlang');if(LANGS.includes(s))l=s}catch(e){}
const BUILT=['ar','en'];
function load(lg){
  if(BUILT.includes(lg)||X[lg])return Promise.resolve();
  return fetch('i18n/admin/'+lg+'.json'+VQ).then(r=>r.ok?r.json():Promise.reject(r.status)).then(j=>{X[lg]=j}).catch(()=>{});
}
// a variable may be a function, so a message built from another translated message follows a language switch too
function t(k,v){
  const row=D[k];if(!row)return k;
  const s=l==='ar'?row[0]:(X[l]&&X[l][k])||row[1];
  return s.replace(/\{(\w+)\}/g,(m,n)=>{if(!v||!(n in v))return m;return String(typeof v[n]==='function'?v[n]():v[n])});
}
// bind(element, fn, attribute?) sets the text (or attribute) now and again after every language switch
function draw(e){Object.entries(e.zi).forEach(([a,f])=>{if(a==='text')e.textContent=f();else e.setAttribute(a,f())})}
function bind(e,f,a){(e.zi=e.zi||{})[a||'text']=f;e.setAttribute('data-zt','');draw(e);return e}
const STATIC=[['data-i18n',null],['data-i18n-ph','placeholder'],['data-i18n-aria','aria-label'],['data-i18n-title','title']];
function apply(){
  const r=document.documentElement;r.lang=l;r.dir=l==='ar'||l==='fa'?'rtl':'ltr';
  document.title=t('title');
  STATIC.forEach(([d,a])=>document.querySelectorAll('['+d+']').forEach(e=>{const s=t(e.getAttribute(d));if(a)e.setAttribute(a,s);else e.textContent=s}));
  document.querySelectorAll('[data-zt]').forEach(draw);
  // parts that ui.js builds
  const top=document.querySelector('button.top');if(top)top.setAttribute('aria-label',t('back_top'));
  const chip=document.querySelector('.lsw');if(chip){chip.setAttribute('aria-label',t('language'));chip.querySelector('.lc').dataset.code=l.toUpperCase()}
  document.querySelectorAll('button[data-lang]').forEach(b=>{const on=b.dataset.lang===l;b.classList.toggle('on',on);b.setAttribute('aria-pressed',on)});
}
document.querySelectorAll('button[data-lang]').forEach(b=>b.addEventListener('click',()=>{
  if(!LANGS.includes(b.dataset.lang))return;
  const lg=b.dataset.lang;l=lg;try{localStorage.setItem('zlang',lg)}catch(e){}
  load(lg).then(()=>{if(l===lg){apply();document.dispatchEvent(new CustomEvent('zadm:lang'))}});
}));
window.zt=t;window.zbind=bind;
window.zloc=()=>({zh:'zh-CN',pt:'pt-BR'}[l]||l);
// an error that can be shown again in another language
window.zerr=(k,v)=>{const e=new Error(t(k,v));e.zt=()=>t(k,v);return e};
// what to show for a caught error
window.zmsg=e=>e.zt||e.message||(()=>t('err'));
apply();
// a saved language that is not built in: show English now, switch as soon as its file arrives
if(!BUILT.includes(l)){const lg=l;load(lg).then(()=>{if(l===lg&&X[lg]){apply();document.dispatchEvent(new CustomEvent('zadm:lang'))}})}
})();
