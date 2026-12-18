## What changed / إيه اللي اتغيّر
<!-- one or two lines -->

## Checklist / قبل ما تدمج
- [ ] Ran `python3 tools/build.py --bump` after any `.js` / `.css` / `i18n` change (شغّلت `--bump`)
- [ ] `npm run verify` passes: check + `lint:strict` + tests (الفحوصات نجحت)
- [ ] Added or updated a test for the change (ضفت اختبار)
- [ ] Added a line to `CHANGELOG.md` under the current version (حدّثت السجل)
- [ ] New site texts are in `i18n/*.json` for every language, or a note says why not (النصوص الجديدة مترجمة)
- [ ] No secrets, tokens or backup files are included (مفيش أسرار)
