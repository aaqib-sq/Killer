# Killer

Killer closes the apps you've used recently — in one tap, quietly.

## How it works

- **One tap, two ways.** With [Shizuku](https://shizuku.rikka.app/) running and
  allowed, Killer closes apps fast through the shell — no Settings pages.
  Without Shizuku it falls back to the same job through Android Settings
  and the accessibility service. Either way, only the apps you pick close.
- **The list is honest.** It shows apps you've used in the last 7 days
  (usage stats + what the accessibility service saw), not a live "running"
  list. Apps you already stopped don't show up — they come back when you
  use them again.
- **Core apps stay open.** Killer itself, SystemUI, Settings, the phone
  service, the launcher and the other ~30 core packages can never close —
  stopping those would break the phone's own screen. Everything else is
  your call: tick what to close, or Close All.
- **A progress screen, not a toast.** While apps close, a full-screen
  ring shows the percentage, the app closing right now, and "App X of Y".
  The Done screen reports only what was verified: "Done.", "Closed X of
  Y", or "Couldn't close them".

## What it never does

- No account, no ads, no data leaves your phone. Fully offline.
- No boosting, no RAM numbers, no fake "instant" claims.
- No scheduled auto-close, no closed-count, no widget — closing is
  always your tap.

## Permissions

Two are needed: **Usage access** (to build the list) and
**Accessibility** (to close through Settings). Two are optional:
**Display over other apps** (keeps the progress visible while Settings
opens) and **Shizuku** (the fast path). Closing works without either
optional one.

## Build

GitHub Actions builds the debug APK on every push and pull request
(`.github/workflows/android.yml`: unit tests, then assemble). Every build
signs with the same debug keystore (restored in CI from the
`DEBUG_KEYSTORE_BASE64` secret), so a new build installs as an update —
never an uninstall. The rules every change follows live in
[`RULES.md`](RULES.md).
