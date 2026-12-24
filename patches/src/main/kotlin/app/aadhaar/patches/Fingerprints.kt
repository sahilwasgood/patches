package app.aadhaar.patches

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

/**
 * Fingerprints for Aadhaar (in.gov.uidai.pehchaan v1.5.8, code 180).
 *
 * The app ships behind PairIP (Google) VM-encryption: `com.pairip.application.Application`
 * wraps the real application, `com.pairip.SignatureCheck.verifyIntegrity` throws on a
 * re-signed APK, and `com.pairip.licensecheck.LicenseClient.checkLicense` binds the Play
 * licensing service from `attachBaseContext`. Those Java entry points are plaintext and
 * pinned by exact class + method below (the PairIP package names are not obfuscated).
 *
 * Layers 2+3 (Splash gates + merged engine) are obfuscated (a..z, a0..), so those
 * fingerprints match on stable string constants and framework APIs instead:
 *  - Splash C(): XposedHelpers class probe + substrate/frida file probes.
 *  - Splash E(): merges the two root-tool package lists (general.b h0/z0) + file list (i0).
 *  - Splash F(): http_proxy Settings.Global + http.proxyHost property probe.
 *  - Splash G() (static): /proc/self/maps + /data/local/tmp + stack-trace scan.
 *  - Splash H() (static): Debug.isDebuggerConnected + TracerPid read.
 *  - fb.a(Context): the merged engine - one static method that shuffles 34 checks
 *    (15 native-bitmask `general.f` + 18 Java `general.c` modes + 1 `general.e`
 *    Xposed-module-marker scan) and returns the first hit. Patching its entry point
 *    retires the whole engine at once.
 *  - general.e.a(Context): the Xposed-module marker scan over every installed app.
 *  - general.c.a(Context): the 19-mode Java check battery (dex body too large for jadx,
 *    matched here by the interface it implements).
 */

/**
 * PairIP application wrapper. `attachBaseContext` runs VMRunner setup, signature
 * verification and the Play license check before the real app starts, so a re-signed
 * build dies here before the UI even appears. Neutralising the two calls (keeping
 * `VMRunner.setContext`, which the encrypted code paths need) lets startup proceed.
 *
 * The class name is not obfuscated, so it is safe to pin exactly.
 */
object PairIpApplicationAttachFingerprint : Fingerprint(
    definingClass = "Lcom/pairip/application/Application;",
    name = "attachBaseContext",
    accessFlags = listOf(AccessFlags.PROTECTED),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
    filters = listOf(
        methodCall(smali = "Lcom/pairip/VMRunner;->setContext(Landroid/content/Context;)V"),
        methodCall(smali = "Lcom/pairip/SignatureCheck;->verifyIntegrity(Landroid/content/Context;)V"),
        methodCall(smali = "Lcom/pairip/licensecheck/LicenseClient;->checkLicense(Landroid/content/Context;)V")
    )
)

/**
 * `com.pairip.SignatureCheck.verifyIntegrity` - hashes the APK signing certificate
 * (SHA-256, Base64) and throws `SignatureTamperedException` on mismatch. Entry-point
 * rewrite to a no-op return.
 */
object SignatureCheckFingerprint : Fingerprint(
    definingClass = "Lcom/pairip/SignatureCheck;",
    name = "verifyIntegrity",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
    filters = listOf(
        methodCall(smali = "Landroid/content/pm/PackageManager;->getPackageInfo(Ljava/lang/String;I)Landroid/content/pm/PackageInfo;")
    )
)

/**
 * `com.pairip.licensecheck.LicenseClient.checkLicense` - starts the Play licensing
 * check (with background re-checks in `initializeLicenseCheck`). Entry-point rewrite
 * to a no-op return stops both the initial and repeated checks.
 */
object LicenseCheckFingerprint : Fingerprint(
    definingClass = "Lcom/pairip/licensecheck/LicenseClient;",
    name = "checkLicense",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;")
)

/**
 * Splash `C()` - Xposed class presence (`de.robv.android.xposed.XposedHelpers`)
 * plus frida/substrate file probes. Instance method returning boolean.
 */
object SplashGateCFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/onboarding/SplashActivity;",
    name = "C",
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        string("de.robv.android.xposed.XposedHelpers")
    )
)

/**
 * Splash `E()` - installed-root-tool blacklist (two merged package lists from
 * `general.b`) plus the 36-path file list. Instance method returning boolean.
 */
object SplashGateEFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/onboarding/SplashActivity;",
    name = "E",
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lin/gov/uidai/pehchaan/general/b;",
            name = "h0"
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lin/gov/uidai/pehchaan/general/b;",
            name = "z0"
        ),
        fieldAccess(
            opcode = Opcode.SGET_OBJECT,
            definingClass = "Lin/gov/uidai/pehchaan/general/b;",
            name = "i0"
        )
    )
)

/**
 * Splash `F()` - HTTP proxy probe (`http_proxy` + `http.proxyHost`).
 * Instance method returning boolean.
 */
object SplashGateFFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/onboarding/SplashActivity;",
    name = "F",
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        string("http_proxy"),
        string("http.proxyHost")
    )
)

/**
 * Splash static `G()` - /proc/self/maps scan (LOADED/frida/xposed), /data/local/tmp
 * listing (frida/gdb/strace) and call-stack scan. Static method returning boolean.
 */
object SplashGateGFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/onboarding/SplashActivity;",
    name = "G",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        string("frida"),
        string("/proc/self/maps")
    )
)

/**
 * Splash static `H()` - debugger probe (`Debug.isDebuggerConnected` + TracerPid
 * read from /proc/self/status). Static method returning boolean.
 */
object SplashGateHFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/onboarding/SplashActivity;",
    name = "H",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
    filters = listOf(
        methodCall(smali = "Landroid/os/Debug;->isDebuggerConnected()Z"),
        string("/proc/self/status")
    )
)

/**
 * The merged security engine entry point: `fb.a(Context)` shuffles 34 checks
 * (native bitmask modes, Java re-implementations, and the general.e marker scan)
 * and returns the first violation as a `util.z` (or null when clean). Forcing a
 * null return retires Layer 3 entirely, in one edit.
 *
 * The class lives under an ML Kit package name; the fingerprint pins the method
 * shape (static, Context in, util.z out) plus the `GeneralCameraFeature.d()`
 * native-verdict call that every run starts with.
 */
object MergedEngineFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/gms/internal/mlkit_vision_document_scanner/fb;",
    name = "a",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Lin/gov/uidai/pehchaan/in/gov/uidai/pehchaan/util/z;",
    parameters = listOf("Landroid/content/Context;"),
    filters = listOf(
        methodCall(smali = "Lin/gov/uidai/pehchaan/general/GeneralCameraFeature;->d()I")
    )
)

/**
 * `general.e.a(Context)` - the Xposed-module marker scan: walks every installed
 * non-system app looking for `xposedmodule`/`xposedminversion` meta-data or
 * `assets/xposed_init` / `META-INF/xposed/java_init.list` zip entries. This is the
 * check that trips on any installed (even disabled) Xposed-module app.
 */
object XposedMarkerScanFingerprint : Fingerprint(
    definingClass = "Lin/gov/uidai/pehchaan/general/e;",
    name = "a",
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;"),
    filters = listOf(
        methodCall(smali = "Landroid/content/pm/PackageManager;->getInstalledApplications(I)Ljava/util/List;")
    )
)

/**
 * Compose Dialog window security flag: `androidx.compose.ui.window.y` applies
 * `Window.setFlags(8192, -8193)` (FLAG_SECURE) when its `secure` boolean is true.
 * The Aadhaar security dialogs go through this path. Rewriting the setFlags call
 * to clearFlags makes every such dialog capturable.
 */
object ComposeDialogSecureFingerprint : Fingerprint(
    definingClass = "Landroidx/compose/ui/window/y;",
    filters = listOf(
        literal(8192),
        methodCall(smali = "Landroid/view/Window;->setFlags(II)V")
    )
)
