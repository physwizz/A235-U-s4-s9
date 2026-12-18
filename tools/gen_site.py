import json, re, os, shutil, html
ROOT='/home/claude/proj/Project-Zest-main'
APP=ROOT+'/android-site/app/src/main'
ar=json.load(open(ROOT+'/i18n/ar.json'))

def esc(s):
    s=s.replace('\\','\\\\').replace("'","\\'").replace('"','\\"').replace('&','&amp;').replace('<','&lt;').replace('>','&gt;')
    s=s.replace('\u200b','')
    if s.startswith('@') or s.startswith('?'): s='\\'+s
    s=s.replace('\n','\\n')
    return s

# (resource name, English text, optional explicit Arabic)
S=[]
def add(name,en,arb=None):
    S.append((name,en,arb if arb is not None else ar.get(en,en)))

add('app_name','Project Zest','Project Zest')
# navigation
add('nav_home','Home'); add('nav_download','Download'); add('nav_features','Features')
add('nav_screens','Screenshots'); add('nav_supported','Supported Phones')
add('nav_install','Install & FAQ'); add('nav_about','The Contributor'); add('nav_settings','Settings')
add('nav_chat','Live Chat'); add('nav_rom_settings','ProjectZesT Settings')
add('nav_addons','Add-ons','الإضافات'); add('nav_privacy','Privacy','الخصوصية')
add('nav_suggest','Have a suggestion?'); add('nav_changelog','Changelog')
add('menu','Menu'); add('back','Back'); add('close','Close'); add('try_again','Try again')
add('loading','Loading…'); add('copied','Copied'); add('copy_link','Copy link'); add('cancel','Cancel'); add('save','Save'); add('send','Send')
# home
add('home_badge','ZestUI Core • Flagship Port & Custom Engineering')
add('home_h1a','Flagship Power.'); add('home_h1b','Engineered by Zest.')
add('home_sub','Born from passion, precision, and countless hours of low-level Android craftsmanship.')
add('home_desc','ProjectZesT brings authentic Samsung flagship intelligence, silky-smooth animations, and exclusive custom-built innovations to devices left behind.',
    'ProjectZesT يجلب ذكاء هواتف سامسونج الرائدة الأصيل، وحركات فائقة النعومة، وابتكارات حصرية مصنوعة خصيصًا إلى الأجهزة المنسية.')
add('home_explore','Explore Builds'); add('home_join_tg','Join Telegram')
add('home_chip1','Silky Frame Pacing'); add('home_chip2','Flagship & Custom Mods'); add('home_chip3','Community Driven')
add('home_explore_kicker','EXPLORE PROJECT ZEST'); add('home_explore_title','Everything in Its Own Place')
add('home_explore_sub','Pick a page to dive in.')
add('home_card_about','Meet Zest and the people behind the ROM.')
add('home_card_features','Preview Samsung flagship ports and ZesT-exclusive features.')
add('home_card_settings','Every settings page, from Dynamic Island to HMA.')
add('home_card_shots','See how the ROM looks.')
add('home_card_supported','See which phone can run Project Zest.')
add('home_card_download','Latest build info and where to get it.')
add('home_cta_kicker','JOIN THE PROJECT ZEST MOVEMENT'); add('home_cta_title','Ready to Experience Project Zest?')
add('home_cta_desc','Follow Zest’s latest releases, explore changelogs, and give your device the flagship experience it always deserved.')
add('home_cta_tg','Try the ROMs on Telegram')
add('home_new_version','New version available','إصدار جديد متاح')
add('maint_title','The site is under maintenance','الموقع تحت الصيانة')
# download
add('dl_title','ROM versions'); add('dl_none','No versions yet.'); add('dl_fail','Could not load the list.')
add('dl_whats_new','What’s new'); add('dl_downloads','downloads'); add('dl_new','New')
add('dl_all_devices','All devices'); add('dl_device','Device'); add('dl_download','Download')
add('dl_changelog_sub','Every build with its notes, size and SHA256, so you can check your download.')
add('dl_report','Report a problem with this build')
add('dl_how','How to install'); add('dl_tap','Tap to download')
add('dl_sha_copied','SHA256 copied','تم نسخ SHA256')
add('dl_hint_verify','Compare the SHA256 of the downloaded file with the code shown here.','قارن كود SHA256 للملف اللي نزلته بالكود المكتوب هنا.')
# features
add('feat_kicker','BEST OF BOTH WORLDS'); add('feat_title','Samsung Flagship DNA + Zest Originals')
add('feat_desc','Every build combines authentic Samsung flagship software with bespoke features engineered from scratch by Zest.')
add('feat_all','All features'); add('feat_flagship','Samsung Flagship Port'); add('feat_exclusive','ProjectZesT-exclusive features')
add('feat_tag_flagship','FLAGSHIP PORT'); add('feat_tag_exclusive','ZEST EXCLUSIVE')
# screenshots
add('shots_kicker','SEE IT IN ACTION'); add('shots_title','Screenshots')
add('shots_sub','A look at ProjectZesT on a real device. Tap a picture to enlarge it.')
for k,e in [('home','Home screen'),('lock','Lock screen editor'),('apps','App drawer'),('settings','Settings'),('intel','Intelligent features'),('about','About phone'),('software','Software information')]:
    add('shot_'+k,e)
# supported
add('sup_kicker','DEVICE SUPPORT'); add('sup_title','Supported Phones')
add('sup_model','Model SM-A235F'); add('sup_name','Samsung Galaxy A23','سامسونج Galaxy A23')
# about
add('about_kicker','PEOPLE BEHIND THE ROM')
add('about_title','About ProjectZesT','عن ProjectZesT')
add('role_dev','Developer / Maintainer'); add('role_owner','Website Owner / Tester / Lead Admin'); add('role_core','Core Contributor')
add('about_rom_kicker','ABOUT THE ROM')
add('tag_oneui','One UI Experience'); add('tag_unica','UN1CA Build System'); add('tag_snap','Snapdragon SoC')
add('about_p1','ProjectZesT is a crafted custom firmware built for Snapdragon-powered Samsung Galaxy devices. Built on the latest iteration of Samsung’s One UI, it pairs clean, refined aesthetics with thoughtful system tweaks and flagship features for an effortless out-of-the-box experience.')
add('about_p2','Powered by the UN1CA build system for automated firmware extraction, precision patching, and clean flashable builds — ProjectZesT is continuously evolving with community feedback and updates.')
add('not_affiliated','Not affiliated with or endorsed by Samsung.')
add('made_by','Made with ❤️ by'); add('copyright','© Project Zest. Independent community project.')
# install
add('inst_kicker','GETTING STARTED'); add('inst_title','Installation Guide')
add('inst_before','Before you start')
add('inst_warn1','Flashing a custom ROM is done at your own risk. Unlocking the bootloader trips Knox permanently on Samsung phones, which can void the warranty and turn off Samsung Pay and Secure Folder.')
add('inst_warn2','Project Zest is an independent community project. It is not affiliated with or endorsed by Samsung.')
add('inst_s1','Requirements'); add('inst_s1p','Get everything ready before you start.')
add('inst_s2','Back up your data')
add('inst_s2p','Back up all your data first. Unlocking the bootloader factory resets your phone, so everything on it will be erased. Follow the steps in order and read each one carefully before you do it.')
add('inst_s3','Unlock the bootloader'); add('inst_s4','Install a recovery'); add('inst_s5','Wipe partitions')
add('inst_s6','Flash the ROM'); add('inst_s7','After installation'); add('inst_s8','Troubleshooting')
add('faq_title','Frequently Asked Questions'); add('faq_kicker','FAQ')
# the long lists are written as string-arrays below
# chat
for e,n in [('Chat rules','chat_rules'),('Be respectful. No insults, hate or harassment.','chat_r1'),('No spam, ads or repeated messages.','chat_r2'),
 ('Do not share personal details (yours or anyone else’s).','chat_r3'),('No illegal or pirated files, and no links to scams.','chat_r4'),
 ('Messages are public. The last 500 are kept, and the admins can delete messages, mute or ban people.','chat_r5'),('I agree','chat_agree'),
 ('Pick a name','chat_pick'),('This is how others will see you. No sign-up needed.','chat_pick_sub'),('Name','chat_name'),('Join chat','chat_join'),
 ('Message','chat_message'),('Your name','chat_your_name'),('Jump to latest','chat_jump'),('Cancel reply','chat_cancel_reply'),
 ('Connecting…','chat_connecting'),('Reconnecting…','chat_reconnecting'),('Offline','chat_offline'),('Not connected, try again','chat_not_connected'),
 ('Online','chat_online'),('Members','chat_members'),('Who\'s online','chat_whos_online'),('Search messages','chat_search'),('Search','chat_search_btn'),
 ('No messages found.','chat_no_results'),('edited','chat_edited'),('Edit','chat_edit'),('Delete my message','chat_delete_own'),('Delete your message?','chat_delete_confirm'),
 ('Editing message','chat_editing'),('It is too late to change this message.','chat_too_late'),('↩ Reply','chat_reply'),('⧉ Copy','chat_copy'),('🚩 Report','chat_report'),
 ('Report this message to the admins?','chat_report_confirm'),('Thanks, the admins will take a look.','chat_reported'),('The chat is locked right now.','chat_locked'),
 ('You are muted until','chat_muted_until'),('You are banned','chat_banned'),('You were removed from the chat for now','chat_kicked'),
 ('Slow down a little…','chat_slow'),('Your message contains a word that is not allowed here.','chat_filtered'),('Links are not allowed in this chat right now.','chat_nolinks'),
 ('That name is reserved, pick another','chat_reserved'),('That name can not be used','chat_bad_name'),('Too many attempts, try later','chat_too_many'),
 ('Today','today'),('Yesterday','yesterday'),('Show more','show_more'),('Bio','chat_bio'),('Color','chat_color'),('My profile','chat_my_profile'),
 ('New messages','chat_new_messages'),('Someone mentioned you or replied to you.','chat_mention'),('you','chat_you'),('Unpin','chat_unpin'),('Choose photo','chat_choose_photo'),
 ('Message sound','chat_sound'),('On','on'),('Off','off'),('Alert me when someone mentions me','chat_alert_mentions')]:
    add(n,e)
add('chat_photo','Photo','صورة'); add('chat_pinned','Pinned message','رسالة مثبتة'); add('chat_typing','is typing…','بيكتب…')
add('chat_online_n','%1$d online','%1$d أونلاين')
add('chat_react','React','تفاعل'); add('chat_post_slow','Wait a few seconds before sending another photo','استنى كام ثانية قبل ما تبعت صورة تانية')
add('chat_bad_photo','This photo could not be used','الصورة دي مينفعش تتستخدم')
add('chat_saved','Saved','اتحفظ'); add('chat_profile_saved','Profile saved','اتحفظ الملف الشخصي')
# suggestions
add('sug_title','Have a suggestion?'); add('sug_name','Your name (optional)'); add('sug_text','Your suggestion')
add('sug_sent','Sent. Thank you!'); add('sug_fail','Could not send. Try again later.')
add('sug_many','Too many suggestions right now. Please try again a bit later.')
# settings
add('set_appearance','Appearance'); add('set_theme','Theme','الثيم'); add('set_light','Light'); add('set_dark','Dark'); add('set_auto','Auto'); add('set_amoled','AMOLED black')
add('set_color','Site color'); add('set_blue','Blue'); add('set_purple','Purple'); add('set_green','Green'); add('set_gray','Gray'); add('set_red','Red'); add('set_orange','Orange'); add('set_teal','Teal')
add('set_alerts','New version alerts'); add('set_alerts_sub','Get a notification when a new build is published.','نبّهني لما يتنشر إصدار جديد.')
add('set_device','My phone model','موديل موبايلي'); add('set_device_sub','Alerts and the build list can be limited to your model (for example A235F).','تقدر تحدّد موديلك (مثلًا A235F) عشان التنبيهات وقايمة الإصدارات تبقى ليه بس.')
add('set_language','Language'); add('set_lang_system','System','لغة النظام')
add('set_version','App version','إصدار التطبيق')
add('set_notif_denied','Notifications are blocked in Android settings','الإشعارات مقفولة من إعدادات أندرويد')
# addons + privacy (Arabic source text)
add('addons_title','Add-ons Center','مركز الإضافات')
add('addons_warn','These tools are by other developers. Use them at your own risk. Back up first.','الأدوات دي من مطورين تانيين، واستخدامها على مسؤوليتك. خد نسخة احتياطية الأول.')
add('addon_magisk_d','Root and modules','Root و modules'); add('addon_ksu_d','Kernel-level root','Root على مستوى الكيرنل'); add('addon_twrp_d','Custom recovery. Make sure it supports your model','Recovery مخصص. اتأكد إنه يدعم موديلك')
add('addons_source','Official source','المصدر الرسمي')
# rom settings gallery
add('romset_title','ProjectZesT Settings'); add('romset_sub','What the ROM adds to the Settings app.','اللي الروم بيضيفه لتطبيق الإعدادات.')
add('romset_note','Read-only preview of the ROM’s settings pages.','معاينة للقراءة فقط لصفحات إعدادات الروم.')
add('open_in_browser','Open in browser','افتح في المتصفح'); add('telegram','Telegram','تيليجرام'); add('github','GitHub','GitHub')
add('share','Share'); add('share_app','Share Project Zest','شارك Project Zest')
add('notif_channel','New versions','الإصدارات الجديدة'); add('notif_title','New Project Zest build','إصدار جديد من Project Zest')

# long lists
FEATS_F=['Based on the latest stable Galaxy A36 firmware','High end animations','EROFS powered','Galaxy S26 wallpapers/\u200bsounds included','Native/live blur support','AOD clock transition support','Extra brightness support','Picture remaster support','Object, shadow and reflection eraser support','Image clipper support','Multi user support','Debloated from useless system services/additional apps','Dual Messenger available for all apps','Custom FlipFont fonts support','Outdoor mode support','Auto PIN confirm with 4 digits','BluetoothLibraryPatcher integrated','KnoxPatch integrated','Extra CSC features enabled (Call recording, Hiya, Network speed in status bar, AltZLife)']
EMO_F=['📱','🎞️','💾','🖼️','🫧','🕘','☀️','✨','🧽','✂️','👥','🧹','💬','🔤','🌞','🔢','🎧','🛠️','📞']
FEATS_E=['One UI Home animations option','Vulkan renderer toggle','Key attestation spoof (TrickyStore) options*','Play Integrity Fix integrated','Ability to hide installed apps (Hide My Applist)','Ability to hide developer options','Allow app downgrade toggle','Allow installing apps with old targetSdk toggle','Allow secure screenshot toggle','Screenshot/screen recording detection toggle','Unlimited backup storage on Google Photos','Games FPS unlock toggle','Disable or Remove apk system','Dynamic Island integrated','Control Center IOS integrated','Statusbar IOS integrated','Debload system apps integrated','Control Center ColorOS integrated','Hide IMEI information']
EMO_E=['🏠','🌋','🔑','✅','🙈','🧑‍💻','⏬','📦','🔒','📷','☁️','🎮','🗑️','🏝️','🎚️','📶','🧼','🎛️','🆔']
assert len(FEATS_F)==len(EMO_F)==19 and len(FEATS_E)==len(EMO_E)==19
REQ=['A PC with a USB cable, Odin, and the platform-tools folder (ADB & Fastboot)','TWRP or OrangeFox','VBMeta Disabler','The ROM zip','Optional: an SD Card or USB OTG drive to keep the files on']
UNLOCK=['Turn on Developer options: go to Settings > About phone > Software information and tap Build number 7 times until “You are now a developer” appears.','Go to Settings > Developer options and turn on OEM unlock.','Boot into Download mode: hold Volume Up + Volume Down, then connect the phone to your PC with a USB cable.','Confirm the unlock on the phone’s screen. It will reset and reboot with the bootloader unlocked.']
RECOV=['Flash TWRP or OrangeFox with Odin.','After flashing, hold Volume Up + Power to boot into recovery.']
WIPE=['In TWRP, go to Wipe > Advanced Wipe.','Select all partitions except SD Card and USB OTG, then swipe to wipe.']
FLASH=['Go to TWRP.','Tap Install.','Select the ROM zip.','Swipe to flash.','Format data (optional).']
AFTER=['Boot into the system and finish the first-time setup.']
src=open(ROOT+'/install.html').read()
trouble=[html.unescape(x).replace('\u2019','\u2019') for x in re.findall(r'<li[^>]*>(.*?)</li>',src[src.index('Troubleshooting'):src.index('Frequently Asked')],flags=re.S)]
trouble=[re.sub(r'<[^>]+>','',t).strip() for t in trouble]
faq=re.findall(r'<summary[^>]*>(.*?)</summary>(.*?)</details>',src,flags=re.S)
FAQ=[]
for q,a in faq:
    q=html.unescape(re.sub(r'<[^>]+>','',q)).strip()
    ps=[html.unescape(re.sub(r'<[^>]+>','',p)).strip() for p in re.findall(r'<p[^>]*>(.*?)</p>',a,flags=re.S)]
    FAQ.append((q,ps))
print(len(trouble),'troubleshooting;',len(FAQ),'faq')

arrays=[('feat_flagship_items',FEATS_F),('feat_exclusive_items',FEATS_E),('inst_req_items',REQ),('inst_unlock_items',UNLOCK),('inst_recovery_items',RECOV),('inst_wipe_items',WIPE),('inst_flash_items',FLASH),('inst_after_items',AFTER),('inst_trouble_items',trouble)]
# FAQ: each q string + one string per answer paragraph joined by \n\n
faq_q=[q for q,_ in FAQ]; faq_a=['\n\n'.join(p for p in ps if not p.startswith('Samsung Galaxy A23')) or 'Samsung Galaxy A23 (SM-A235F)' for _,ps in FAQ]
arrays+= [('faq_questions',faq_q),('faq_answers',faq_a)]

# privacy (Arabic only on the site -> same text, English summary)
PRIV_AR=[('البيانات اللي بنحفظها',[ 'الاقتراحات: الاسم (اختياري) والنص والتاريخ، وممكن تتبعت لمدير المشروع على تيليجرام.','عنوان IP: بيتحفظ مؤقتًا للحد من الإزعاج ومحاولات الدخول الغلط (من دقيقة لـ15 دقيقة).','الإشعارات: لو فعّلتها بنحفظ بيانات الاشتراك وموديل موبايلك لو اخترته، عشان نبعتلك التنبيه المناسب.','التحميلات: عدّاد لكل إصدار، وعدّاد شهري لكل مصدر لينك من غير أي بيانات عنك.']),
 ('الشات المباشر',['بنحفظ الاسم المستعار والرسايل والتفاعلات (آخر 500 رسالة بس)، وبتظهر لأي حد داخل الشات.','بنحفظ معرّف مشفّر لمتصفحك أو جهازك (مش بيظهر لحد) عشان نقدر نمنع التخريب ونحظر المخالفين.','لو اتحظرت: بنحفظ بصمة مشفّرة (hash) لعنوان IP لمدة 24 ساعة بس، ومش بنحفظ الـ IP نفسه.','صاحب المشروع يقدر يمسح أي رسالة أو يحظر أي مستخدم. لو عايز رسالتك تتمسح كلمنا.']),
 ('على جهازك',['تفضيلات زي اللغة والثيم والألوان، واسمك المستعار ومعرّف الشات، وآخر قايمة إصدارات اتحمّلت.']),
 ('خدمات خارجية',['الموقع والشات والبوت بيشتغلوا على Cloudflare، وفيه روابط لتيليجرام.'])]
PRIV_EN=[('Data we keep',['Suggestions: the name (optional), the text and the date. They may be forwarded to the project manager on Telegram.','IP address: kept briefly to limit abuse and wrong login attempts (one to 15 minutes).','Notifications: if you turn them on we keep your subscription data and your phone model if you picked one, so we can send the right alert.','Downloads: a counter per build and a monthly counter per link source, with no data about you.']),
 ('Live chat',['We keep the nickname, messages and reactions (the last 500 only). Anyone in the chat can see them.','We keep an encrypted id of your device (never shown to anyone) so we can stop abuse and ban offenders.','If you are banned: an encrypted hash of your IP address is kept for 24 hours only, never the IP itself.','The project owner can delete any message or ban any user. Ask us if you want a message of yours removed.']),
 ('On your device',['Preferences such as language, theme and colours, your chat nickname and id, and the last list of builds that was loaded.']),
 ('External services',['The site, chat and bot run on Cloudflare, and there are links to Telegram.'])]
for i,(h,items) in enumerate(PRIV_EN):
    add(f'priv_h{i}',h,PRIV_AR[i][0])
    arrays.append((f'priv_items{i}',items))
PRIV_ITEMS_AR={f'priv_items{i}':PRIV_AR[i][1] for i in range(4)}

def arr_ar(name,items):
    if name in PRIV_ITEMS_AR: return PRIV_ITEMS_AR[name]
    return [ar.get(x,x) for x in items]

def write(path,lang):
    lines=['<?xml version="1.0" encoding="utf-8"?>','<resources>']
    for n,en,a in S:
        t=a if lang=='ar' else en
        fmt=' formatted="false"' if '%' in t and '$' not in t else ''
        lines.append(f'    <string name="{n}"{fmt}>{esc(t)}</string>')
    for n,items in arrays:
        its=arr_ar(n,items) if lang=='ar' else items
        lines.append(f'    <string-array name="{n}">')
        for x in its: lines.append(f'        <item>{esc(x)}</item>')
        lines.append('    </string-array>')
    lines.append('</resources>')
    os.makedirs(os.path.dirname(path),exist_ok=True)
    open(path,'w',encoding='utf-8').write('\n'.join(lines)+'\n')
write(APP+'/res/values/strings.xml','en')
write(APP+'/res/values-ar/strings.xml','ar')
# emoji lists as Kotlin
open('/home/claude/gen/emoji.json','w').write(json.dumps({'f':EMO_F,'e':EMO_E},ensure_ascii=False))
# images
D=APP+'/res/drawable-nodpi'
os.makedirs(D,exist_ok=True)
for src_name,dst in [('shot-home','shot_home'),('shot-lockscreen','shot_lock'),('shot-apps','shot_apps'),('shot-settings','shot_settings'),('shot-intelligent','shot_intel'),('shot-about-phone','shot_about'),('shot-software','shot_software'),('a23','device_a23'),('boda','av_boda'),('avatar','av_zest'),('reepcx','av_reepcx')]:
    shutil.copy(ROOT+f'/assets/img/{src_name}.webp',D+f'/{dst}.webp')
print('strings:',len(S),'arrays:',len(arrays))
