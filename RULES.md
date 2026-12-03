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

## R11 — Naya enable-card Home par bhi lazmi (Slice 13)
Permissions screen sirf pehli-baari setup par dikhta hai — jiska setup ho chuka hai use wo screen kabhi nahi dikhti. **Har naya enable-card Home screen par bhi hona lazmi hai**, warna feature maujood hokar bhi band hai (Slice 12 ka Shizuku card isi liye Aaqib ko dikha hi nahi). Home wala card Permissions wale card ke teenon states (NotRunning / NeedsPermission / Ready) bilkul waise hi dikhayega, aur kabhi closing ko gate nahi karega.

## R12 — User Keep Safe list (Slice 14)
Har row par taala dabao to woh app protected ho jaye; choice PERSISTED (SharedPreferences, reboot ke baad bhi rahe). Pehli baar alarm clock (`com.sec.android.app.clockalarm`, fallback `com.google.android.deskclock` / `com.android.deskclock`) + phone app (`com.samsung.android.dialer`) pehle se protected. Protected app kabhi band nahi hoti — dono paths par, Close All mein bhi nahi, single-X par bhi nahi. Core blocklist (R1) jaisi hai waisi rahe. F1: list load hone se pehle Close All kabhi na chale — saare checks SharedPreferences se synchronous padhte hain, aur seeding ViewModel ke init mein pehli list se pehle hoti hai.

## R13 — Done honesty (Slice 14)
Done screen sirf verified states gin-ti hai. All closed → mint "Done."; partial → amber "Closed X of Y"; none → "Couldn't close them". "Already stopped" = already closed (not "not closed"). "1 apps" kabhi nahi — "1 app". F2: "Already stopped" ko closed ginne se counts double na hon — ek skip ek hi jagah gina jaye.

## R14 — True words (Slice 14)
"running" hatao — list 7-din ki usage + accessibility-observed se banti hai, live "running" nahi. Likho: "12 apps to close", "Nothing to close right now", "much faster" ("instant" nahi), fast path par "Settings screens appear…" nahi, Permissions par background wali line sach karo, "Tap one to close it" hatao (row tap se kuch nahi hota, sirf X band karta hai). Row subtitle: "108 min this week", "Detected" hatao. Core → "Protected" + "These stay open to keep your phone safe"; Other → "System apps".

## R15 — List layout (Slice 14)
Header content (title, subtitle, search, Select all, Shizuku card) scrolling list ke ANDAR; sirf tabs pinned (stickyHeader); `imePadding()`; 5+ rows dikhne chahiye; search results keyboard ke upar dikhne chahiye. F4: tabs / Shizuku card scroll mein kho na jayein — tabs stickyHeader se pinned rahenge.

## R16 — System apps out of Close All (Slice 14)
Bulk close (Close All / Close selected) mein `isSystem` apps skip karo; single-X se band karna pehle jaisa rahe. Close All button ka count hamesha asal queue se mile (F3: button count aur queue ek hi `closable` list se bante hain). Verify-fail ki wajah "failed" / "Could not verify force stop" ki jagah "Restarted itself" likho — SIRF jab stop asal mein attempt hua ho (shell call safal, ya Settings confirm click hua ho); F5: bina attempt ke "Restarted itself" kabhi mat likho.

## R17 — Select-all row hamesha dikhe (Slice 16, superseded Slice 15)
Select-all/Deselect-all + Refresh row tabs ke saath `stickyHeader` mein pinned rahegi — kabhi scroll mein kho nahi jayegi. Slice 14 (R15) mein use scrolling list ke andar dalna galti thi: user ko "Select All kaam nahi kar raha" laga. Pinned row ek line ki patli rahegi taaki 5+ rows dikhte rahen.

## R18 — Taala: khula vs band, kabhi ek hi glyph do rangon mein nahi (Slice 16)
Unprotected row par KHULA taala (open shackle) dikhega — band taala grey rang mein kabhi nahi, kyunki user ko har row "pehle se locked" lagi thi. Protected row par band taala hara + "Kept safe" subtitle, pehle jaisa; dobara dabao to unlock (toast "Removed from Keep Safe"). "Select all • N" mein ginti hamesha woh hogi jo asal mein tick hogi (bulk-closable apps) — naam kabhi jhooth nahi bolega.

## R19 — 6-jaancha UI dhancha (Slice 16, Claude ka framework)
Har screen har badlav ke baad in 6 se jaanchi jayegi: **Sach** (shabd wahi jo app karta hai) / **Padhna** (size, contrast, kuch kata to nahi) / **Tap** (≥56dp, alag-alag, label wahi jo hota hai) / **Fit** (keyboard, sabse bada font, chhoti screen) / **Look** (gol kone, laal/mint, bade button, sirf dark) / **Shabd** (gair-technical aadmi samjhe). Har situation par: Permissions (pehli baar / aadhi / poori), Home (3 tabs, loading, khali, search + keyboard), Shizuku card (3 states), Closing (tez/dheema, Done ke 3 haal), dialogs + toast, sabse bada font.
