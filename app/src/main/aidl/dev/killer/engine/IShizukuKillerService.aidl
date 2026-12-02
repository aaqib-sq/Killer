// Slice 12 — Shizuku fast close.
// The privileged side of the fast path. This interface runs inside Shizuku's
// user-service process (shell UID 2000), NOT in Killer's own process, so it
// carries only plain values — no Context, no app singletons, no callbacks.
package dev.killer.engine;

interface IShizukuKillerService {
    /** Force-stop one package via `am force-stop`. True only when the command exited 0. */
    boolean forceStopPackage(String packageName);

    /** Contract version of this service. The app refuses a bound service whose version differs (stale process after an update). */
    int getContractVersion();
}
