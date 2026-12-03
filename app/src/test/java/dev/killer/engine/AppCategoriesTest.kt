package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCategoriesTest {

    @Test
    /**
     * Ported from TRMX-GUI AppCategoriesTest (PR #70, 09c8f722). The Termux bridge
     * entries are gone because Killer has no bridge; the rest of the blocklist is
     * unchanged, so "core is never closable" is a tested guarantee, not a comment.
     */
    fun testCorePackagesAreNeverKillable() {
        val critical = listOf(
            "dev.killer",
            "android",
            "com.android.systemui",
            "com.google.android.systemui",
            "com.android.settings",
            "com.google.android.settings",
            "com.samsung.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.providers.telephony",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.android.inputmethod.latin",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.android.keychain",
            "com.android.providers.settings",
            "com.android.shell",
            "com.android.networkstack",
            "com.google.android.networkstack",
            "com.samsung.android.incallui",
            "com.samsung.android.settings",
            "com.custom.rom.systemui",
        )

        for (pkg in critical) {
            assertTrue("Expected $pkg to be marked as CORE", AppCategories.isCore(pkg))
            assertFalse("Expected $pkg to NOT be killable", AppCategories.isKillable(pkg))
        }
    }

    @Test
    fun testNonCoreAppsAreKillable() {
        val nonCore = listOf(
            "com.sec.android.app.samsungapps",
            "com.samsung.android.themestore",
            "com.samsung.android.game.gamehome",
            "com.sec.android.app.voicenote",
            "com.samsung.android.dialer",
            "com.google.android.apps.recorder",
            "com.google.android.dialer",
            // Slice 19 (2026-12-03): Bluetooth, NFC, Google ext.services
            // core list se hataye gaye — ab aam apps ki tarah closable hain.
            "com.android.bluetooth",
            "com.android.nfc",
            "com.google.android.ext.services",
        )

        for (pkg in nonCore) {
            assertFalse("Non-core app $pkg must not be CORE", AppCategories.isCore(pkg))
            assertTrue("Non-core app $pkg must be killable", AppCategories.isKillable(pkg))
        }
    }

    @Test
    fun testSlice19RemovedPackagesAreKillable() {
        // Slice 19 (2026-12-03, user ka order): Bluetooth, NFC aur Google
        // ext.services CORE_PACKAGES se hataye gaye — rokne se koi bada
        // nuksaan nahi, aur battery bhi khate hain. Ab ye aam apps ki tarah
        // closable hain: bulk Close All inhe bhi band kar sakta hai.
        // Ye test pin karta hai ki teeno core NAHI rahe — aur dynamic
        // patterns (isCore ke endsWith rules) bhi inhe core na banayein.
        val removed = listOf(
            "com.android.bluetooth",
            "com.android.nfc",
            "com.google.android.ext.services",
        )

        for (pkg in removed) {
            assertFalse("Slice 19: $pkg must NOT be CORE", AppCategories.isCore(pkg))
            assertTrue("Slice 19: $pkg must be killable", AppCategories.isKillable(pkg))
            assertFalse("Slice 19: $pkg must NOT be in CORE_PACKAGES", AppCategories.CORE_PACKAGES.contains(pkg))
        }
    }

    @Test
    fun testDialerUiVsPhoneServiceDistinction() {
        // Critical safety distinction from design plan:
        // Phone service (com.android.phone) is CORE and must NEVER be stopped.
        // Dialer UI (com.samsung.android.dialer / com.google.android.dialer) is killable UI.
        assertTrue(AppCategories.isCore("com.android.phone"))
        assertFalse(AppCategories.isKillable("com.android.phone"))

        assertTrue(AppCategories.isKillable("com.samsung.android.dialer"))

        assertTrue(AppCategories.isKillable("com.google.android.dialer"))
    }

    @Test
    fun testUnknownPackagesDefaultToUnknown() {
        val unknownPkg = "com.thirdparty.randomgame"
        assertFalse(AppCategories.isCore(unknownPkg))
        assertTrue(AppCategories.isKillable(unknownPkg))
    }

    @Test
    fun testDynamicCorePatterns() {
        val dynamicCore = listOf(
            "com.oem.custom.systemui",
            "com.android.systemui",
            "com.google.android.settings",
            "com.samsung.android.settings",
            "com.android.settings",
            "com.oem.telecom",
            "com.carrier.telephony",
            "com.samsung.android.incallui",
            // Killer has no Termux bridge (the TRMX tree did), so this is a generic
            // OEM plugin: it must NOT be core, since nothing depends on it.
        )
        assertFalse(
            "An arbitrary OEM plugin must stay closable",
            AppCategories.isCore("com.oem.customplugin"),
        )

        for (pkg in dynamicCore) {
            assertTrue("Expected dynamic pattern match for $pkg", AppCategories.isCore(pkg))
            assertFalse("Expected $pkg to not be killable", AppCategories.isKillable(pkg))
        }
    }

    @Test
    fun testBlankOrEmptyPackagesAreProtected() {
        assertTrue(AppCategories.isCore(""))
        assertTrue(AppCategories.isCore("   "))
        assertFalse(AppCategories.isKillable(""))
    }

    @Test
    fun testIsKillableRunningRules() {
        // 1. User-installed apps (isSystem = false)
        val userApp = "com.spotify.music"
        assertTrue(
            "Recent user-installed app must be killable running",
            AppCategories.isKillableRunning(packageName = userApp, isSystem = false, isRunning = true),
        )
        assertFalse(
            "Non-running user-installed app must NOT be in Recent tab",
            AppCategories.isKillableRunning(packageName = userApp, isSystem = false, isRunning = false),
        )

        // 2. Vendor apps (isSystem = true)
        val vendorApp = "com.sec.android.app.popupcalculator"
        assertTrue(
            "Recent vendor app must be killable running",
            AppCategories.isKillableRunning(packageName = vendorApp, isSystem = true, isRunning = true),
        )
        assertFalse(
            "Non-running vendor app must NOT be in Recent tab",
            AppCategories.isKillableRunning(packageName = vendorApp, isSystem = true, isRunning = false),
        )

        // 3. System apps NOT in old suggestion list
        // v5 Rule 1: active AND NOT core. Hardcoded suggestion list removed.
        val unlistedSystem = "com.samsung.android.knox.containercore"
        assertTrue(
            "Recent unlisted system app must be in Recent tab",
            AppCategories.isKillableRunning(packageName = unlistedSystem, isSystem = true, isRunning = true),
        )
        assertFalse(
            "Non-running unlisted system app must NOT be in Recent tab",
            AppCategories.isKillableRunning(packageName = unlistedSystem, isSystem = true, isRunning = false),
        )

        // 4. Core system apps can NEVER be in Recent tab, even if running
        val coreList = listOf(
            "dev.killer",
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.gms",
            "com.android.phone",
            "com.sec.android.app.launcher",
            "com.custom.rom.systemui",
        )
        for (corePkg in coreList) {
            assertFalse(
                "Core package $corePkg can NEVER be in Recent tab even if running",
                AppCategories.isKillableRunning(packageName = corePkg, isSystem = true, isRunning = true),
            )
            assertFalse(
                "Core package $corePkg can NEVER be in Recent tab when not running",
                AppCategories.isKillableRunning(packageName = corePkg, isSystem = true, isRunning = false),
            )
        }
    }

    @Test
    fun testRecentTabExcludesAllCoreBlocklistPackages() {
        // Enforce code guarantee: every single package in CORE_PACKAGES must return false for isKillableRunning
        for (pkg in AppCategories.CORE_PACKAGES) {
            assertFalse(
                "Package $pkg in CORE_PACKAGES must never be in Recent tab",
                AppCategories.isKillableRunning(packageName = pkg, isSystem = true, isRunning = true),
            )
            assertFalse(
                "Package $pkg in CORE_PACKAGES must never be in Recent tab even if flagged user-installed",
                AppCategories.isKillableRunning(packageName = pkg, isSystem = false, isRunning = true),
            )
        }
    }

    @Test
    fun testSystemAppsTabCanNeverContainInstalledThirdPartyPackages() {
        // v3 Spec Rule 2 & 3: System apps must contain ZERO installed third-party packages, running or not.
        val installedApps = listOf(
            "in.gov.uidai.aadhaar",
            "com.spotify.music",
            "com.whatsapp",
            "org.videolan.vlc",
            "com.supercell.clashofclans",
            "com.thirdparty.anyapp",
        )

        for (pkg in installedApps) {
            // Test with running = true
            assertFalse(
                "Installed third-party app $pkg (running) must NEVER belong to System apps tab",
                AppCategories.belongsToSystemTab(packageName = pkg, isSystem = false, isRunning = true),
            )
            // Test with running = false
            assertFalse(
                "Installed third-party app $pkg (not running) must NEVER belong to System apps tab",
                AppCategories.belongsToSystemTab(packageName = pkg, isSystem = false, isRunning = false),
            )

            // Also test with AppInfo object overload
            val runningAppInfo = AppInfo(
                packageName = pkg,
                label = pkg,
                isSystem = false,
                isRunning = true,
            )
            assertFalse(
                "AppInfo for $pkg (running) must NEVER belong to System apps tab",
                AppCategories.belongsToSystemTab(runningAppInfo),
            )

            val stoppedAppInfo = AppInfo(
                packageName = pkg,
                label = pkg,
                isSystem = false,
                isRunning = false,
            )
            assertFalse(
                "AppInfo for $pkg (not running) must NEVER belong to System apps tab",
                AppCategories.belongsToSystemTab(stoppedAppInfo),
            )
        }
    }

    @Test
    fun testNonRunningInstalledAppAppearsInNoTab() {
        // v3 Spec Rule 2: If user-installed and NOT running -> appears NOWHERE (neither Recent nor System apps).
        val userApps = listOf(
            "in.gov.uidai.aadhaar",
            "com.spotify.music",
            "com.whatsapp",
        )

        for (pkg in userApps) {
            val inRunning = AppCategories.isKillableRunning(packageName = pkg, isSystem = false, isRunning = false)
            val inSystemTab = AppCategories.belongsToSystemTab(packageName = pkg, isSystem = false, isRunning = false)
            val isCore = AppCategories.isCore(pkg)

            assertFalse("Non-running installed app $pkg must NOT be in Recent tab", inRunning)
            assertFalse("Non-running installed app $pkg must NOT be in System apps tab", inSystemTab)
            assertFalse("Installed app $pkg must NOT be in Protected tab", isCore)
            // Mathematically verified: matches zero tabs.
        }
    }

    @Test
    fun testRecentInstalledAppAppearsOnlyInRecentTab() {
        // v3 Spec Rule 2 & 4: If user-installed and RUNNING -> Recent tab ONLY.
        val userApps = listOf(
            "in.gov.uidai.aadhaar",
            "com.spotify.music",
            "com.whatsapp",
        )

        for (pkg in userApps) {
            val inRunning = AppCategories.isKillableRunning(packageName = pkg, isSystem = false, isRunning = true)
            val inSystemTab = AppCategories.belongsToSystemTab(packageName = pkg, isSystem = false, isRunning = true)
            val isCore = AppCategories.isCore(pkg)

            assertTrue("Recent installed app $pkg must be in Recent tab", inRunning)
            assertFalse("Recent installed app $pkg must NOT be in System apps tab", inSystemTab)
            assertFalse("Installed app $pkg must NOT be in Protected tab", isCore)
        }
    }

    @Test
    fun testSystemAppsTabContainsOnlyNonCoreSystemApps() {
        // v5 Spec Rule 2: System apps tab content = non-core SYSTEM apps that are NOT in Recent (not active).

        // 1. Non-running vendor app -> belongs to System apps
        val vendorApp = "com.sec.android.app.popupcalculator"
        assertTrue(
            "Non-running vendor app must belong to System apps tab",
            AppCategories.belongsToSystemTab(packageName = vendorApp, isSystem = true, isRunning = false),
        )
        // When running, it belongs to Recent tab, NOT System apps
        assertFalse(
            "Recent vendor app belongs to Recent, NOT System apps",
            AppCategories.belongsToSystemTab(packageName = vendorApp, isSystem = true, isRunning = true),
        )

        // 2. System app NOT in old suggestion list -> belongs to System apps when inactive, Recent when active
        val unlistedSystem = "com.samsung.android.knox.containercore"
        assertTrue(
            "Non-running unlisted system app must belong to System apps tab",
            AppCategories.belongsToSystemTab(packageName = unlistedSystem, isSystem = true, isRunning = false),
        )
        assertFalse(
            "Recent unlisted system app belongs to Recent, NOT System apps",
            AppCategories.belongsToSystemTab(packageName = unlistedSystem, isSystem = true, isRunning = true),
        )

        // 3. Core system apps -> can NEVER belong to System apps tab
        for (pkg in AppCategories.CORE_PACKAGES) {
            assertFalse(
                "Core package $pkg must NEVER belong to System apps tab (running)",
                AppCategories.belongsToSystemTab(packageName = pkg, isSystem = true, isRunning = true),
            )
            assertFalse(
                "Core package $pkg must NEVER belong to System apps tab (not running)",
                AppCategories.belongsToSystemTab(packageName = pkg, isSystem = true, isRunning = false),
            )
        }
    }

    @Test
    fun testUsageStatsWindowIs7Days() {
        // v7 Spec: Window changed from 24 hours to 7 days so apps used over the week appear in Recent
        assertEquals(7 * 24 * 60 * 60 * 1000L, AppKillerEngine.USAGE_STATS_WINDOW_MS)
    }

    @Test
    fun testV7StoppedExclusionFromRecentAndSystemApps() {
        val userPkg = "com.spotify.music"
        val vendorPkg = "com.sec.android.app.popupcalculator"
        val corePkg = "com.android.systemui"

        // 1. User app: stopped app must appear in NEITHER Recent NOR System apps
        val stoppedUserApp = AppInfo(
            packageName = userPkg,
            label = "Spotify",
            isSystem = false,
            isRunning = false,
            isStopped = true,
            isActive = true, // even if it was active by some signal
        )
        assertFalse("Stopped user app must NOT be in Recent", AppCategories.isRunning(stoppedUserApp))
        assertFalse("Stopped user app must NOT belong to other", AppCategories.belongsToSystemTab(stoppedUserApp))
        assertFalse("Stopped user app is not core", AppCategories.isCore(userPkg))

        // 2. Vendor app: stopped vendor app must appear in NEITHER Recent NOR System apps
        val stoppedVendorApp = AppInfo(
            packageName = vendorPkg,
            label = "Calculator",
            isSystem = true,
            isRunning = false,
            isStopped = true,
            isActive = false,
        )
        assertFalse("Stopped vendor app must NOT be in Recent", AppCategories.isRunning(stoppedVendorApp))
        assertFalse("Stopped vendor app must NOT belong to other", AppCategories.belongsToSystemTab(stoppedVendorApp))
        assertFalse("Stopped vendor app is not core", AppCategories.isCore(vendorPkg))

        // 3. Core app: stopped core app still appears in Protected tab
        val stoppedCoreApp = AppInfo(
            packageName = corePkg,
            label = "System UI",
            isSystem = true,
            isRunning = false,
            isStopped = true,
            isActive = true,
        )
        assertFalse("Stopped core app can NEVER be running", AppCategories.isRunning(stoppedCoreApp))
        assertFalse("Stopped core app can NEVER belong to other", AppCategories.belongsToSystemTab(stoppedCoreApp))
        assertTrue("Core app belongs to Protected tab", AppCategories.isCore(corePkg))

        // 4. Overloads check
        assertFalse(
            AppCategories.isRunning(packageName = vendorPkg, isStopped = true, isActive = true),
        )
        assertFalse(
            AppCategories.belongsToSystemTab(packageName = vendorPkg, isSystem = true, isStopped = true, isActive = false),
        )
        assertFalse(
            AppCategories.belongsToSystemTab(packageName = vendorPkg, isSystem = true, isStopped = true, isActive = true),
        )
    }

    @Test
    fun testMetaAi74HourEvidenceWindow() {
        val metaAi = "com.facebook.stella"
        assertFalse("Meta AI must not be core", AppCategories.isCore(metaAi))

        // Used 74.7 hours ago
        val diffMs = (74.7 * 60 * 60 * 1000L).toLong()
        assertTrue("74.7h must be strictly within 7-day window", diffMs < AppKillerEngine.USAGE_STATS_WINDOW_MS)

        // When NOT stopped: eligible and running
        assertTrue(
            "Meta AI (not stopped, active within 7d window) must be Recent",
            AppCategories.isRunning(packageName = metaAi, isStopped = false, isActive = true),
        )

        // When stopped: excluded from Recent and System apps
        assertFalse(
            "Meta AI when stopped must NOT be Recent",
            AppCategories.isRunning(packageName = metaAi, isStopped = true, isActive = true),
        )
        assertFalse(
            "Meta AI when stopped must NOT be in System apps",
            AppCategories.belongsToSystemTab(packageName = metaAi, isSystem = false, isStopped = true, isActive = true),
        )
    }


    @Test
    fun testV5EligibilityRules() {
        // Verification 1: Active non-core SYSTEM app NOT in old suggestion list now belongs to Recent
        val activeUnlistedSystem = "com.samsung.android.knox.containercore"
        assertFalse(AppCategories.isCore(activeUnlistedSystem))
        assertTrue(
            "Active non-core SYSTEM app NOT in old suggestion list belongs to Recent",
            AppCategories.isKillableRunning(packageName = activeUnlistedSystem, isSystem = true, isRunning = true),
        )
        assertFalse(
            "Active non-core SYSTEM app must NOT belong to System apps",
            AppCategories.belongsToSystemTab(packageName = activeUnlistedSystem, isSystem = true, isRunning = true),
        )

        // Verification 2: Non-active installed app belongs to NO tab
        val nonActiveInstalled = "com.spotify.music"
        assertFalse(
            "Non-active installed app must NOT belong to Recent",
            AppCategories.isKillableRunning(packageName = nonActiveInstalled, isSystem = false, isRunning = false),
        )
        assertFalse(
            "Non-active installed app must NOT belong to System apps",
            AppCategories.belongsToSystemTab(packageName = nonActiveInstalled, isSystem = false, isRunning = false),
        )
        assertFalse(
            "Non-active installed app must NOT belong to Core",
            AppCategories.isCore(nonActiveInstalled),
        )

        // Verification 3: Core app can NEVER be selected or in Recent/System apps
        val coreApp = "com.android.systemui"
        assertTrue(AppCategories.isCore(coreApp))
        assertFalse(AppCategories.isKillable(coreApp))
        assertFalse(
            "Core app can never be in Recent even if active",
            AppCategories.isKillableRunning(packageName = coreApp, isSystem = true, isRunning = true),
        )
        assertFalse(
            "Core app can never belong to System apps",
            AppCategories.belongsToSystemTab(packageName = coreApp, isSystem = true, isRunning = false),
        )
    }
}
