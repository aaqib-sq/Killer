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
