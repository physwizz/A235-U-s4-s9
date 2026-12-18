# Security notes, release notes & feature APIs

Moved out of the root `README.md` (unchanged text). Back to [README](../README.md).

## الحماية العامة
- `.assetsignore` بيمنع نشر `zestest` و`tools` و`src` وأي `.zip`/`.env` مع الموقع.
- `_headers` فيه security headers وCSP. الـ `script-src` بقت `'self'` بس (من غير `unsafe-inline`)، فممنوع أي `<script>` جوه صفحة أو `onclick=` في HTML. حط الكود في ملف `.js` واربطه بـ `addEventListener`. لو صفحة اتكسرت بعد التعديل، افتح الـ console وشوف الـ host المحظور وضيفه في `connect-src`/`img-src`.
- `/admin/*` على `zestest` عليه `ADMIN_LIMITER` (60 طلب/دقيقة لكل IP). الـ namespace_id لازم يفضل مختلف عن الشات.
- مستحسن جدًا: حط **Cloudflare Access** (Zero Trust) قدام `admin.html` عشان الصفحة نفسها تبقى مقفولة قبل الباسورد. ده من لوحة Cloudflare، مش من الكود.
- الباسورد بيتخزن في `sessionStorage` طول الجلسة (والأدمن بيخرج بعد 15 دقيقة خمول). ماتفتحش لوحة الأدمن من متصفح مش بتاعك.

## أدوات (`tools/`)
- `python3 tools/build.py --bump`: بيصغّر `src/style.css` إلى `style.css`، ويزوّد رقم `?v=` في كل الصفحات واسم كاش الـ service worker. شغّله بعد أي تعديل في JS/CSS (لازم، لأن `_headers` بيكاش الـ JS/CSS سنة `immutable`). عدّل `src/style.css` مش `style.css`.
- `python3 tools/set-domain.py --site https://دومينك`: بيغيّر الدومين في `config.js` والصفحات والـ sitemap والـ robots و`_headers` و`ALLOWED` في الشات. بعده انشر الموقع و`zestest` من جديد.


## تحديث الأمان والسرعة (الإصدار 103)
- **لوحة الأدمن**: الدخول بيبدّل الباسورد بتوكن مؤقت (`/admin/session`، 15 دقيقة بيتجدد مع كل طلب). الباسورد مابيتخزنش في المتصفح. الباسورد الخام لسه شغال للبوت.
- **CORS والشات**: القايمة في مكان واحد `zestest/origins.js`. الدومين = `SITE_URL` (أو `DEFAULT_SITE` لو مش متظبط). المتغير الاختياري `EXTRA_ORIGINS` (مفصول بفواصل) بيسيب عنوان قديم شغال وقت النقل. `localhost` مسموح بس لما الطلب نفسه رايح لـ localhost (`wrangler dev`).
- **عدّاد التحميلات** بقى في مفتاح منفصل `dlcnt:<id>` (مابيعيدش كتابة الإصدار). العدد القديم بيتجمع معاه تلقائي.
- **`PUB_LIMITER`** (ratelimit جديد، `namespace_id` 2003): بيحمي الاقتراحات والاشتراك والتحميل قبل أي كتابة KV.
- **كاش 30 ثانية** في ذاكرة الـ Worker لـ `/roms` و`/latest` و`/site` (بيتمسح مع أي تعديل من الأدمن على نفس النسخة).
- **اللغات**: `lang.js` بقى صغير (2KB) وكل لغة في `i18n/<code>.json` بتتحمل لما تتختار. عدّل الترجمة في ملف اللغة.
- **Service worker**: HTML شبكة أولًا، والباقي من الكاش ويتحدّث في الخلفية.
- `observability` متفعّلة في `zestest/wrangler.jsonc` (Workers Logs).


## تحديث الجودة (الإصدار 105)
- **الـ Worker اتقسم لملفات** تحت `zestest/parts/` (`core` و`extras` و`bot` و`chat`). نفس الكود بالظبط، و`zestest/index.js` بقى بس الربط والحماية. النشر زي ما هو: `cd zestest && npx wrangler deploy`.
- **`tools/build.py`** و**`tools/set-domain.py`** اتضافوا. بعد أي تعديل في JS/CSS شغّل `python3 tools/build.py --bump`. لو عندك `src/style.css` بيصغّره كمان.
- الـ inline styles كلها اتنقلت لـ CSS: صفحات `about` و`install` و`settings` لها `about.css` و`install.css` و`settings.css`، وكلاسات `hub.js` وبانر الـ install في `style.css`. `style-src` بقى `'self'` + Google Fonts بس.
- الـ Service Worker بيعمل precache للصفحات الأساسية، وبيفتح الرئيسية لو النت قاطع.
- لسه من لوحة Cloudflare (مش من الكود): **Cloudflare Access** قدام `admin.html`.


## ملاحظات إضافية
- `boot.js` بيتحمّل في `<head>` ويظبط اللغة والاتجاه (RTL) والثيم قبل أول رسمة، فمفيش وميض. `lang.js` بيكمّل الباقي.
- `sitemap.xml`: تاريخ `lastmod` بيتحسب من محتوى الصفحة نفسها (محفوظ في `.build-hashes.json`)، فبيشتغل صح حتى في CI اللي بيعمل clone سطحي. الـ `?v=` لوحده مش بيغيّر التاريخ.
- `.build-hashes.json` لازم يتّرفع مع الكود (`npm run check` بيفشل من غيره). مش بيتنشر على الموقع لأنه في `.assetsignore`.
- `npm test` = `node --test` (من غير مسار) عشان يشتغل على كل إصدارات Node.

## تحديثات الأمان والمراقبة (جديد)
- **الدخول**: مسارات `/admin/*` بتقبل توكن الجلسة (`zs_...`) بس. الباسورد أو كود الفريق بيتقبلوا في `POST /admin/session` وبس. لو عندك سكريبت قديم: متغير `ALLOW_RAW_AUTH=1`.
- **جلسة المالك** مبقتش بتخزّن الباسورد (بصمة بس)، وتغيير `ADMIN_PASSWORD` أو `SESSION_SECRET` بيقفل كل الجلسات.
- **التحقق بخطوتين (TOTP)**: من لوحة الأدمن > إعدادات الموقع. للمالك بس، وكود الفريق مش متأثر.
- **عدّادات الحد من الطلبات** بقت Durable Object اسمه `RateLimiter` (binding `RL`، migration `v2` في `zestest/wrangler.jsonc`). من غير الـ binding بيرجع للـ KV.
- **`GET /health`**: 200 لو KV شغّال والـ cron اشتغل في آخر 3 ساعات، غير كده 503. وبيتبعت تنبيه تيليجرام لو الـ cron أو النسخة الاحتياطية فشلوا.
- **SHA-256** اختياري لكل إصدار (حقل في لوحة الأدمن، وبيرجع في `/roms`).
- **Push**: الاشتراك بيقبل `lang` و`topics` (`rel` / `news`)، و`/admin/notify` بياخد `topic`.
- الكود اتقسّم: `chain.js` (جدول المسارات) و`auth-routes.js` و`cors.js` و`public-cache.js` و`monitor.js` و`limiter.js` و`totp.js`.

## Local RUM and feature switches (v207)
- The site includes `rum.js`, which observes Web Vitals and runtime errors locally. Collection is **off by default**. A visitor can explicitly opt in from the browser console with `ZestRUM.enable()`; the browser stores only daily aggregates for up to 14 days. Nothing is transmitted. Use `ZestRUM.snapshot()` for the current page, `ZestRUM.history()` for saved aggregates, `ZestRUM.export()` to export a JSON report, `ZestRUM.disable()` to stop collection, and `ZestRUM.clear()` to clear stored aggregates.
- `feature-flags.js` exposes browser-local kill switches. Available flags: `adaptiveLite`, `predictivePrefetch`, and `chatVirtualization`. Use `ZestFlags.set('predictivePrefetch', false)` to disable one, `ZestFlags.is('adaptiveLite')` to inspect it, and `ZestFlags.reset()` to restore defaults. Overrides affect only the current browser and are not sent to the server.
- Older chat history now restores the first visible message as a scroll anchor when earlier messages are prepended, reducing jumps when message heights vary.
- The CI test suite contains a blocking release gate for these privacy, behavior, and bundle-size invariants. The separate Lighthouse workflow still audits the deployed site on its configured schedule/manual trigger; it is not automatically run against an unpublished build.

## Performance Center (v208)
Open `performance.html` from Settings to inspect browser-reported LCP, approximate INP, CLS, FCP, long tasks, connection and device capability hints. Adaptive Lite can be toggled there. Local RUM history is opt-in and remains on the device; export and clear actions are user initiated. Browser support varies, so unavailable metrics are shown as dashes.


## Resilience APIs (v209)

`resilience.js` exposes `window.ZestResilience`: `enqueue(payload, kind)`, `pending()`, `remove(id)`, and `flush(handler)` for an explicit app-owned sync handler; `saveDraft(key, value)`, `restoreDraft(key)`, `clearDraft(key)`, and `drafts()` for draft recovery; plus `backup()`, `restoreBackup(data)`, `setAccessibility(name, value)`, and `diagnostics()`. Generic queue items are not sent automatically. Draft recovery is opt-in: a page must explicitly save the draft it owns. Settings backups contain only validated appearance/accessibility preferences, never chat history, credentials, or form contents.

## Release readiness and isolated staging checks

- `npm run verify` runs the repository, architecture, lint, and full automated test gates.
- Production deployment from GitHub Actions is manual only: run **CI** with `deploy_production=true`; the `production` Environment should require an independent reviewer. Pushes and pull requests never deploy.
- To smoke-test an already provisioned isolated staging environment, set repository Actions variables `STAGING_SITE_URL` and `STAGING_API_URL`, then run **Staging smoke test**. It performs GET-only checks and refuses URLs matching either production origin in `config.js`. It does not provision, deploy, migrate, or write data.
- Staging must use separate Cloudflare resources and a separately reviewed Durable Object migration plan. Do not reuse the production KV namespace or the `transferred_classes` migration in an unisolated environment.
- The Android directory currently has no Gradle wrapper/root settings files in this archive, so an Android Gradle build cannot be certified from this repository snapshot.
