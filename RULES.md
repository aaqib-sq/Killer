# Killer — RULES.md

Slice 12 (2026-12-02) se. Ye niyam har aage ke slice par laagu hain — naya kaam shuru karne se pehle inhe padho.

## R1 — Fast path sirf tab
Shizuku fast path sirf tab jab Shizuku chal raha ho AND permission mili ho. Dono mein se ek bhi na ho to purana Settings engine, chupchaap, bina ruke.

## R2 — Galat app kabhi band nahi hogi
Keep Safe + protected packages + launcher ki jaanch shell command se PEHLE hogi, baad mein nahi. Shizuku path mein label guard ka koi matlab nahi — package naam hi pehchan hai.

## R3 — Exit code saboot nahi
Shell ka exit code 0 bhi kaafi nahi — har app par FLAG_STOPPED se verify hoga, jaise Settings path mein hota hai. Verify na ho to "Could not verify force stop".

## R4 — Purana engine achhoota
Settings wala engine fallback ke taur par waisa ka waisa rahega. Usmein koi behaviour change nahi.

## R5 — Signature lock
Har build ek hi debug keystore se; fingerprint match karke hi delivery. (Slice 9.)

## R6 — Shizuku card optional
Permissions screen mein Shizuku card optional hai — Continue bina Shizuku ke bhi milega. Shizuku kabhi closing ya Continue ko gate nahi karega.

## R7 — Beech mein Shizuku mar jaye to
Baki apps fallback se band hongi — run kabhi atkega nahi, crash nahi hoga. Binder death, permission revoke, bind timeout — sab fail-closed.

## R8 — Koi root nahi, koi naya Android runtime permission nahi
Sirf Shizuku app ke andar ek baar allow. App khud koi naya runtime permission nahi maangti.

## R9 — Overlay / progress UI waisa ka waisa
Ring, naam, seek line — kuch nahi badlega.

## R10 — Tests + CI green ke bina merge nahi
Naye logic ke unit tests; CI green + fingerprint match, tabhi merge.

## Rule PF — Pehle 5 fail-tarike socho (Slice 12 se)
Koi bhi naya rasta banane se pehle, kam se kam 5 tarike likho jinse ye fail ho sakta hai, aur har ek ka jawab code mein do:
- F1 — Shizuku chal hi nahi raha (reboot ke baad): `pingBinder()` se pakdo, fallback chalao, card par status dikhao.
- F2 — Permission denied / revoked: har app se pehle check; denied ho to us app ke liye fallback.
- F3 — Binder beech mein mar gaya: catch karke fallback; run jaari rahega.
- F4 — System app auto-restart (Google jaisi): FLAG_STOPPED verify pakdega — "Could not verify". Tez hone ka matlab galat report nahi.
- F5 — Manifest mein ShizukuProvider bhool gaye / galat version: build + CI + device check mein pakda jayega; provider entry + version verify karke hi merge.

## Shizuku API — verified facts (13.1.5)
- `Shizuku.newProcess()` **deprecated + private static** hai — kabhi use mat karo. UserService hi supported rasta hai.
- `Shizuku.UserServiceArgs` **nested class** hai. `processNameSuffix` **MANDATORY** hai (bina iske `forAdd()` NPE deta hai). `daemon` ka **default TRUE** hai — hamesha `.daemon(false)` set karo.
- UserService process mein Killer ka Application subclass kabhi nahi banta, `onCreate()` nahi chalta. Service ke andar koi singleton, Context API, ya ContentResolver use mat karo.
- `bindUserService(args, conn)` void hai; `unbindUserService(args, conn, remove)` — run end par `remove=true`.
- `ShizukuStatus` mein "installed" state nahi hai — `pingBinder()` hi kaafi hai; package naam guess mat karo.
- `ShizukuProvider` **`<application>` ke ANDAR** likhna lazmi hai — `<manifest>` ke andar seedha likhne par AAPT "unexpected element <provider>" dekar build fail karta hai (Slice 12, CI ne pakda).

## R11 — Naya enable-card Home par bhi lazmi (Slice 13, Slice 16 mein sudhara)
Permissions screen sirf pehli-baari setup par dikhta hai — jiska setup ho chuka hai use wo screen kabhi nahi dikhti. **Har naya enable-card Home screen par bhi hona lazmi hai**, warna feature maujood hokar bhi band hai (Slice 12 ka Shizuku card isi liye Aaqib ko dikha hi nahi). Home wala card Permissions wale card ke states bilkul waise hi dikhayega, aur kabhi closing ko gate nahi karega. **Slice 16 (F) se sudhar:** jab Shizuku Ready ho to Home par bada card NAHI dikhta — sirf header mein chhota "⚡ Fast close on" pill; bada card sirf NotRunning / NeedsPermission mein dikhta hai, jahan kuch karna baaki ho.

## R13 — Done honesty (Slice 14)
Done screen sirf verified states gin-ti hai. All closed → mint "Done."; partial → amber "Closed X of Y"; none → "Couldn't close them". "Already stopped" = already closed (not "not closed"). "1 apps" kabhi nahi — "1 app". F2: "Already stopped" ko closed ginne se counts double na hon — ek skip ek hi jagah gina jaye.

## R14 — True words (Slice 14)
"running" hatao — list 7-din ki usage + accessibility-observed se banti hai, live "running" nahi. Likho: "12 apps to close", "Nothing to close right now", "much faster" ("instant" nahi), fast path par "Settings screens appear…" nahi, Permissions par background wali line sach karo, "Tap one to close it" hatao (row tap se kuch nahi hota, sirf X band karta hai). Row subtitle: "108 min this week", "Detected" hatao. Core → "Protected" + "These stay open to keep your phone safe"; Other → "System apps".

## R15 — List layout (Slice 14)
Header content (title, subtitle, search, Select all, Shizuku card) scrolling list ke ANDAR; sirf tabs pinned (stickyHeader); `imePadding()`; 5+ rows dikhne chahiye; search results keyboard ke upar dikhne chahiye. F4: tabs / Shizuku card scroll mein kho na jayein — tabs stickyHeader se pinned rahenge.

## R16 — "Restarted itself" wording (Slice 14, kept in Slice 17)
Verify-fail ki wajah "failed" / "Could not verify force stop" ki jagah "Restarted itself" likho — SIRF jab stop asal mein attempt hua ho (shell call safal, ya Settings confirm click hua ho); F5: bina attempt ke "Restarted itself" kabhi mat likho.

(Slice 17: is rule ka pehla hissa — bulk close mein `isSystem` apps skip karo — REVERTED hai. Bulk close ab wapas pre-Slice-14 jaisa hai: har non-core app bulk-closable hai.)

## R17 — Select-all row hamesha dikhe (Slice 16, superseded Slice 15)
Select-all/Deselect-all + Refresh row tabs ke saath `stickyHeader` mein pinned rahegi — kabhi scroll mein kho nahi jayegi. Slice 14 (R15) mein use scrolling list ke andar dalna galti thi: user ko "Select All kaam nahi kar raha" laga. Pinned row ek line ki patli rahegi taaki 5+ rows dikhte rahen.

## R19 — 6-jaancha UI dhancha (Slice 16, Claude ka framework)
Har screen har badlav ke baad in 6 se jaanchi jayegi: **Sach** (shabd wahi jo app karta hai) / **Padhna** (size, contrast, kuch kata to nahi) / **Tap** (≥56dp, alag-alag, label wahi jo hota hai) / **Fit** (keyboard, sabse bada font, chhoti screen) / **Look** (gol kone, laal/mint, bade button, sirf dark) / **Shabd** (gair-technical aadmi samjhe). Har situation par: Permissions (pehli baar / aadhi / poori), Home (3 tabs, loading, khali, search + keyboard), Shizuku card (3 states), Closing (tez/dheema, Done ke 3 haal), dialogs + toast, sabse bada font.

## R20 — Slow-path timer budget (Slice 18)
Slow (Settings/Accessibility) path ke timer sirf itne hain — **poll 50ms, first-attempt timeout 2000ms, dialog wait 1000ms, post-confirm delay 150ms, verify budget 500ms (5 x 100ms), inter-app delay 100ms** (constants `SLOW_PATH_*` in `AppKillerEngine.kt`; test `SlowPathTimersTest`). Best case mein ~25–30% ki bachat — Shizuku jitna tez kabhi nahi, kyunki Settings ka page system kholta hai. **In timers ko aur chhota karne se pehle device par check lazmi; label guard (§5.2, shared 4+ letter word), second attempt (API 33+ par 2), aur FLAG_STOPPED verify KABHI nahi hatana** — trim sirf waqt ka hai, suraksha ka nahi.

## Slice 17 — User Keep Safe REMOVED (2026-12-03, his device verdict)
User Keep Safe (lock) POORA hata diya — taala uske raste mein aa raha tha aur Select All sirf 11 apps tick karta tha. Bulk close = saare non-core apps; woh kisi app ko khud uncheck karke bachata hai. User lock kabhi dobara mat lagana — sirf uske saaf hukm par. (R12 aur R18 hata diye; R16 ka system-skip hissa revert.)

## Slice 19 — Bluetooth, NFC, Google ext.services core list se hataye (2026-12-03, his order)
Safe-list audit (2026-12-03) mein ye 3 debatable nikle the — rokne se koi bada nuksaan nahi, aur battery bhi khate hain. Uske hukm par (`"Ye teeno bhi daal do"`) inhe `CORE_PACKAGES` se hata diya — ab ye aam apps ki tarah closable hain. Baaki 30 core entries genuinely zaroori hain, unhe chheda nahi. **Asar (delivery mein chetavni lazmi):** bulk Close All ab in 3 ko bhi band kar sakta hai — Bluetooth band hoga to earbuds/watch disconnect honge; NFC band hoga to tap-payment us waqt nahi chalega.

## Slice 20 — Repo cleanup / Diwali safai (2026-12-03)
Poori repo ki safai — ZERO behaviour change. Koi feature add/remove nahi, koi protection/timer/UI change nahi.
- **Hataya (dead code):** `AppDiagnosticInfo` + uske overloads (Diagnostics Slice 6 mein hata tha, class reh gayi thi); `isKillableRunning` ke 4 overloads jinhe koi call nahi karta (sirf 3-arg wala test-surface rehta hai); `getRunningPackages` (koi caller nahi); `KillerUiState.count` (koi use nahi); unused tokens (`KillerType.Caption`, `KillerMotion.MS_PER_APP`, `KillerColors.CardHighlight`); unused deps (`ui-tooling-preview`, `ui-tooling` — repo mein ek bhi `@Preview` nahi); `ShizukuHomeCard` ki dead Ready branches (card Ready mein render hi nahi hota); `AppInfo.category` + `AppCategory` enum + `categoryFor` (field kabhi padha hi nahi jata — sirf bhara jata tha); one-shot Slice 1 scaffolding (`scripts/extract_killer.py`, `scripts/patches/`).
- **Naam saaf kiye:** `belongsToOtherTab` → `belongsToSystemTab` (tab ka naam Slice 14 se "System apps" hai); `AppTab.Running` → `AppTab.Recent` + `selectedRunning`/`toggleRunning`/`selectRunning`/`clearRunning`/`closeSelectedRunning`/`runningCount` → Recent family (label Slice 16 se "Recent" hai). Engine ka `isRunning` predicate aur `runningMinutes` (foreground minutes) ke naam sahi hain — unhe chheda nahi.
- **Stale comments sach kiye:** "24-hour window" → "7-day window" (engine, 2 jagah); "TRMX App Killer" → "Killer" (engine + service class docs); "dots" → "seek line", "Coral" → "Accent" (overlay docs); `Pill` doc "{n} running" → counts; `Eye` icon doc; R11 (Ready mein bada card nahi, sirf pill); ViewModel mein `toast` ke upar galat-jagah doc.
- **Dedup:** Done title ab ek jagah (`doneTitleOf`) — ClosingScreen aur `DoneSummary.title()` dono wahi use karte hain; `summarizeKillReport` ab `isFailureReason` use karta hai (inline list nahi); KillerRoot cost line ke liye `shouldShowCostLine` helper use karta hai.
- **Style:** fully-qualified naam (HomeScreen, Chrome, ClosingScreen, PermissionsScreen, KillerRoot) ki jagah imports; unused imports hataye (`Column` KillerRoot, `Color` PermissionsScreen, HomeScreen ke `animateColorAsState`/`tween`/`KillerMotion`/`getValue`).
- **minSdk-guaranteed dead branches:** minSdk 33 hai, isliye `Build.VERSION.SDK_INT` checks jo hamesha true hain, hata diye (engine mein 5: TIRAMISU ×3, Q, P; service mein LOLLIPOP) — sirf then-branch rakha, behaviour bilkul waisa ka waisa. `Build` import dono files se hata.
- **CHHEDA NAHI (kyun):** `PREFS_NAME = "trmx_app_killer_prefs"` — rename karne se stored observed-packages orphan ho jate (data migration); sirf cosmetic ke liye data khona galat hai. `KeepReason` single-value enum — `reasonToKeep` ka live return type hai, vocabulary ka extension point hai. Fast-path verify `repeat(8)` — timing hai, chhedna mana hai. `isKillable` + 3-arg `isKillableRunning` — tests mein pin hain, isliye rehte hain. BOM bump (list animation ke liye) — user ka faisla: skip.
