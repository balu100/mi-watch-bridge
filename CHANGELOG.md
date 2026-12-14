# Changelog

## 0.1.0-alpha.1 — 2026-12-14

First combined-project preview of **Mi Watch Bridge**.

- Preserve upstream WFF complication keep-alive, refresh and boot behavior.
- Add an independently enabled, read-only native sleep monitor using Xiaomi Topic 5.
- Record state, duration, score, evaluation, connection status and observed DailyRemind flags in bounded local logs.
- Add manual app-owned DND testing, separate from the user's manual DND.
- Include a debug-only Wear OS Health Services activity-capability probe.
- Rebrand the launcher, UI, notification and Gradle project; preserve the installed diagnostic application ID.
- Publish research findings and reproducible test instructions.

**Known limitations:** automatic sleep-triggered DND is not enabled. Daytime state 3 is ambiguous; genuine state 5/4 delivery remains unverified. Native CPC access is not demonstrated for ordinary apps. Battery impact and combined-build regression testing are pending. Preview builds may use different debug signing keys; preserve the existing installation and export logs before any uninstall.
