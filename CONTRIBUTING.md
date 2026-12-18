# Contributing / المساهمة

Short version (English), then the same in Egyptian Arabic.

1. `npm install` (once, it also enables the pre-commit hook).
2. Edit any `.js`, `.css` or `i18n/*.json` file.
3. `python3 tools/build.py --bump` (the files are cached for a year; the new `?v=` number is what gives visitors the new version).
4. `npm run verify` (checks + lint + tests).
5. Open a pull request. CI repeats the same checks.

Adding a page: copy an existing `.html`, give it its own `<title>` (60 chars max) and `<meta name="description">`, a canonical link, and add it to `sitemap.xml` (unless it is `noindex`). `tests/seo.test.mjs` fails if any of that is missing.

Adding a FAQ question: copy a `<details>` block in `install.html` and re-generate the FAQ JSON-LD (the test tells you when the counts differ).

## بالعربي
1. `npm install` مرة واحدة.
2. عدّل أي ملف `.js` أو `.css` أو `i18n/*.json`.
3. شغّل `python3 tools/build.py --bump` (الملفات متكاشة سنة، ورقم `?v=` هو اللي بيوصّل النسخة الجديدة للزوار).
4. شغّل `npm run verify`.
5. افتح Pull Request، والـ CI هيكرر نفس الفحوصات.

صفحة جديدة: انسخ صفحة موجودة، وحط لها `<title>` مختلف (60 حرف بالكتير) و`description` ورابط canonical، وضيفها في `sitemap.xml` (إلا لو `noindex`). `tests/seo.test.mjs` بيفشل لو ناقص حاجة.
