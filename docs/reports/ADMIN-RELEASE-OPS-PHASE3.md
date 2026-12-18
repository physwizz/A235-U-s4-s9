# Project Zest Admin — Release Operations Phase 3

## Included
- Local release-readiness checks before creating a new release: name, summary, HTTPS download URL, changelog, and SHA-256 (or an explicit deferral acknowledgement).
- A release preview based on the current form values.
- A comparison view against an existing release for name, summary, URL, and changelog.
- Existing release creation, notification, and publishing endpoints remain unchanged.
- Mirrored admin HTML/JS/CSS assets into the Android public asset directory and refreshed the Android snapshot manifest.

## Scope and limitations
- Readiness checks run in the admin browser. They are not a server-side approval workflow.
- No scheduled publishing or automatic deployment was added because the existing API does not provide those operations.
- Editing an already-published release retains the existing edit behavior; the preflight gate applies to creating a new release.
- The original classic `admin.css` was not modified.
