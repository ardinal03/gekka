## Summary

<!-- Briefly explain what changed and why. -->

## Changes
-

## Verification
- [ ] `./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest` passes
- [ ] `./gradlew :data:lintDebug :engine:lintDebug :app:lintDebug` reports **0 warnings**
- [ ] `bash .agents/skills/token-efficient-dev/scripts/check_docs.sh` passes with **0 errors**
- [ ] `./gradlew :app:assembleRelease :app:lintVitalRelease` succeeds (if code/resources touched)
- [ ] Matching `docs/vertical/*`, `docs/horizontal/*`, or `docs/maps/*` synced (if architecture/UX changed)
