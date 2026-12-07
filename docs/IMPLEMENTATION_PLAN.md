# IMPLEMENTATION_PLAN

Phase 1 AUDIT - done, this report set.
Phase 2 CRITICAL FIXES - BUG-01 to BUG-05 fixed in this change; build and unit tests are the evidence.
Phase 3 CAPTURE ENGINE - IPv4/IPv6/TCP/UDP/DNS/TLS/QUIC parsing present and unit tested. Remaining: IPv6 relay verification on device.
Phase 4 APP SELECTION - installed-app discovery, icons, search, single select via addAllowedApplication. Multi-select deferred: the selector UI is single-select by design.
Phase 5 ANALYSIS - flow tracking, confidence labels, byte counters present. Correlation limits documented in docs/ARCHITECTURE.md.
Phase 6 PYTHON BACKEND - not started. Blocked on nothing technical; needs the DTO contract first.
Phase 7 GEMINI - not started. Needs a user-supplied API key and phase 6 evidence store.
Phase 8 UI INTEGRATION - existing controls are wired. New screens for backend and Gemini cannot exist before phases 6 and 7.
Phase 9 DEVICE TESTING - blocked: no physical device in this environment.
Phase 10 RELEASE - APK builds and is published per version; full release criteria cannot be met without phase 9.

## Rule applied

No feature is marked complete without a build or test behind it. Phases 6, 7, 9 and the root and API-debug modules are reported as not implemented or blocked rather than claimed.
