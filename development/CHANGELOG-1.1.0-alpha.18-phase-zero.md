# Alpha.18 phase zero — Build 48 test candidate

Baseline: Build 47 (alpha.17.3), with Alpha.18 Steps 1–4 at 82e3a8e59ca4a16e7632ec4dc3c1658454fed5fa.

- Fix five unresolved qualified references in GameSurfaceView by using explicit Techniques / TechniqueKind imports; no combat or balance change.
- Reserve versionCode 48 and alpha.18 versionName for the explicitly authorized debug test APK.
- Require both Android unit regression and native screenshot tests before assembling the intermediate debug APK. Keep permanent test signing local and use the pinned certificate documented in AGENTS.md.
- Keep currency migration, new permanent shop, daily rewards, advertising and general balancing out of scope.
- Test and signing results pending; CI intermediate APK is NOT an installable update handoff.
