package org.siloserver.silo.kids.device

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/**
 * The two ways Android can keep a child inside Silo Kids.
 *
 * Pinning ("screen pinning") holds the app on screen until a grown-up unpins
 * it with the tablet's own gesture. Being the home screen means the Home
 * button and a restart both land here. Neither needs special privileges, so a
 * tablet can refuse either; every call fails quietly and reports what is true.
 */
object TabletLock {
    private const val HOME_ALIAS = "org.siloserver.silo.kids.HomeAlias"

    fun isPinned(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return manager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }

    /** Pins the app, or unpins it, to match [wanted]. Android asks the grown-up to confirm a pin. */
    fun setPinned(activity: Activity, wanted: Boolean) {
        val pinned = isPinned(activity)
        runCatching {
            if (wanted && !pinned) activity.startLockTask()
            if (!wanted && pinned) activity.stopLockTask()
        }
    }

    /**
     * Whether this tablet lets an app replace its home screen. Amazon's Fire
     * tablets do not, so the option is not offered there.
     */
    fun canBeHomeScreen(): Boolean = !Build.MANUFACTURER.equals("Amazon", ignoreCase = true)

    /** True when the Home button opens Silo Kids. */
    fun isHomeScreen(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /**
     * Offers Silo Kids as a home screen and opens Android's chooser, where the
     * grown-up picks it. Returns false when the tablet has no such chooser.
     */
    fun offerAsHomeScreen(activity: Activity): Boolean {
        setHomeAlias(activity, enabled = true)
        return openHomeSettings(activity)
    }

    /** Stops offering Silo Kids as a home screen; Android falls back to the tablet's own. */
    fun stopBeingHomeScreen(context: Context) {
        setHomeAlias(context, enabled = false)
    }

    fun openHomeSettings(activity: Activity): Boolean =
        runCatching { activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }.isSuccess

    fun openAndroidSettings(activity: Activity): Boolean =
        runCatching { activity.startActivity(Intent(Settings.ACTION_SETTINGS)) }.isSuccess

    private fun setHomeAlias(context: Context, enabled: Boolean) {
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            context.packageManager.setComponentEnabledSetting(
                ComponentName(context.packageName, HOME_ALIAS),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
