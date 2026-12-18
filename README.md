# Project Zest

<!-- CI badge: replace OWNER/REPO with your GitHub repo and uncomment
[![CI](https://github.com/OWNER/REPO/actions/workflows/ci.yml/badge.svg)](https://github.com/OWNER/REPO/actions/workflows/ci.yml)
-->

> **English summary.** A static website (plain HTML/CSS/JS, no framework) for the Project Zest custom ROM, plus one Cloudflare Worker (`zestest/`) that serves the API: ROM releases, suggestions, web-push, an admin panel with sessions and 2FA, a Telegram bot and a live chat (Durable Object). The site is deployed with Workers Assets, the Worker with Wrangler.
>
> ```
> npm install
> python3 tools/build.py --bump   # after any js/css/i18n change (bumps the ?v= cache number)
> npm run verify                  # checks + lint + tests
> npm run deploy                  # Worker first, then the site (needs a Cloudflare login/token)
> ```
> Secrets and variables are listed in `docs/configuration.md` (`ADMIN_PASSWORD` and `VAPID_SUBJECT` are required; `SESSION_SECRET` is strongly recommended). This file is in Egyptian Arabic; details live in `docs/`.


موقع ثابت (HTML/CSS/JS) للروم، ومعاه Cloudflare Worker اسمه `zestest`.

## الشكل العام
```
المتصفح ──► موقع ثابت (Workers Assets: projectzest)
   │
   ├─ fetch ─► zestest (Worker واحد)
   │             ├─ index.js   دخول الأدمن + CORS + كاش 30 ثانية + cron
   │             ├─ session.js جلسات الأدمن (KV)           ← جديد
   │             ├─ backup.js  نسخة يومية على R2 (اختياري) ← جديد
   │             └─ parts/     core (إصدارات/اقتراحات/Push) • extras • bot (تيليجرام) • chat (WebSocket)
   └─ ws ────► ChatRoom (Durable Object)        KV: ZEST      AI: Workers AI
```

## شكل المجلدات
```
/                    صفحات HTML + JS/CSS الأساسية (لازم تفضل في الجذر: الكاش و?v= و sw.js مبنيين على كده)
assets/img/          صور المحتوى: لقطات الشاشة (shot-*/thumb-*) وصور المساهمين وصورة الجهاز (a23)
icon-*.png, og.jpg   في الجذر عن قصد: الـ manifest والـ meta tags والبوت بيشاوروا عليهم
i18n/                ترجمات الموقع (10 لغات)
i18n/admin/          ترجمات لوحة الإدارة (8 لغات بتتحمّل عند الاختيار؛ العربي والإنجليزي جوّا admin-lang.js)
tools/               build.py • check.py • set-domain.py • self-host-fonts.py • restore-backup.mjs
tests/               اختبارات الـ Worker (node --test)
zestest/             الـ Worker
android-logcat/      تطبيق Zest Log (تحليل logcat والكراشات) — التفاصيل في android-logcat/README.md
android-player/      تطبيق Zest Player (مشغّل موسيقى بتصميم Aurora Glass)
android-downloader/  تطبيق Zest Downloader (تنزيل صوت/فيديو من اللينكات بـ yt-dlp) — التفاصيل في android-downloader/README.md
```
صورة جديدة للمحتوى: حطها في `assets/img/` واكتب مسارها كامل (`assets/img/xxx.webp?v=N`). `tools/check.py` بيفشل لو الملف مش موجود.

## ملفات مولّدة / ملفات إعداد
- **`config.js`**: مكان واحد لعناوين الموقع والـ API والـ WebSocket (`SITE` / `API` / `WS`). بيتحمّل في الصفحات وفي `sw.js`، ومش بيتكاش (`no-cache`). لتغيير الدومين استخدم `python3 tools/set-domain.py --help` بدل التعديل اليدوي.
- **`.build-hashes.json`**: بصمة لكل ملف `.js` / `.css` / `i18n/*.json` وقت آخر `--bump`. `tools/build.py --check` بيقارنها بالملفات الحالية، ولو ملف اتعدّل من غير bump الفحص بيفشل (لأن `_headers` بيكاش الملفات سنة كاملة). **ماتعدّلهاش بإيدك**؛ بتتولّد من `python3 tools/build.py --bump`.
- **قايمة `PRE` في `sw.js`** (بين `PRE:start` و`PRE:end`): بتتولّد برضه من `build.py`.
- **رقم `?v=`**: بيزيد في كل `--bump`، وهو اللي بيخلّي الزوار ياخدوا النسخة الجديدة. ومرتبط باسم الكاش `zest-vN` في `sw.js`.

## Zest Foundation (v218)

مراجعة الأساس الهندسي وخطوات التحقق: راجع `FOUNDATION.md`. شغّل `npm run foundation` للفحص المحلي (فحص البناء والاختبارات، مع إظهار الأدوات غير المتاحة كتحذيرات صريحة). ده مش أمر نشر، ومش بديل عن `npm run verify` أو اختبار الموقع بعد النشر.

## Architecture & تنظيم المشروع
- خريطة المعمارية وقواعد الاعتماديات: `docs/architecture/overview.md`.
- القرارات المعمارية المسجلة: `docs/architecture/adr/`.
- `npm run architecture:check`: يفحص حدود Worker، ويمنع إضافة مجموعات اعتماد دائرية جديدة، ويتأكد من سلامة نسخة Android المعبأة.
- `npm run architecture:snapshot`: يعتمد بصمات ملفات Android الحالية بعد مراجعة تغيير مقصود؛ لا تشغّله لمجرد تجاوز فشل الفحص.
- ملفات الموقع العامة تظل في الجذر عمدًا حاليًا؛ نقلها يحتاج طبقة Build تحافظ على كل المسارات المنشورة والـ Service Worker.

## قبل أي نشر
```
npm install            # مرة واحدة (wrangler)
python3 tools/build.py --bump   # بعد أي تعديل في js/css/i18n
npm run verify         # الثلاثة تحت مع بعض (check + lint + test)
npm run check          # نسخ ?v= + قايمة الكاش في sw.js + syntax + روابط + هيدرز
python3 tools/check.py --i18n   # النصوص اللي لسه ناقصة ترجمة في كل لغة
# حد الترجمة الناقصة بينزل لوحده كل شهر: 65% في 2026-12 ثم أقل بنقطتين كل شهر (تحت 30% لأ). لو لغة عدّت الحد npm run check بيفشل. الجدول في tools/check.py، وI18N_MAX_MISSING=NN بيلغيه (100 يقفل الفحص). تعديل الأرقام: I18N_START / I18N_STEP / I18N_FLOOR في tools/check.py
npm run lint           # ESLint (أخطاء حقيقية بس، مش تنسيق)
# npm install بيفعّل .githooks/pre-commit: بيرفض الـ commit لو نسيت --bump
npm test               # اختبارات الجلسات والنسخ الاحتياطي والـ CORS + فحص HTML وإمكانية الوصول (tests/html.test.mjs)
```
الـ GitHub Action (`.github/workflows/ci.yml`) بيعمل نفس الفحوصات في كل push، وبينشر لو ضفت Secrets: `CLOUDFLARE_API_TOKEN` و`CLOUDFLARE_ACCOUNT_ID`.

## فهرس التوثيق
- [docs/configuration.md](docs/configuration.md): المتغيرات والـ Secrets، الجلسات، تدوير الأسرار، النسخ الاحتياطي (R2)، النشر والـ Rollback.
- [docs/worker-and-bot.md](docs/worker-and-bot.md): تشغيل الموقع، الـ Worker، بوت تيليجرام (الحماية/النقاط/المسابقات/الدعم)، الشات المباشر.
- [docs/features-and-updates.md](docs/features-and-updates.md): الحماية العامة، ملاحظات الإصدارات، RUM وPerformance وResilience، جاهزية الإصدار.
- [docs/architecture/overview.md](docs/architecture/overview.md): المعمارية وقواعد الاعتماديات.
- [docs/reports/](docs/reports/): تقارير المراحل والمراجعات (Admin phases، Security audit، Staging، v241–v245، ...).
- ملفات الجذر: `CHANGELOG.md` • `FOUNDATION.md` • `CONTRIBUTING.md` • `SECURITY_AUDIT.md` • `ANDROID_APP.md`.
