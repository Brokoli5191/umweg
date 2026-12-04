package app.brokoli5191.umweg

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import app.brokoli5191.umweg.feature.settings.LauncherIcon
import app.brokoli5191.umweg.feature.settings.LauncherIcons

/**
 * The launcher icons. Each is an `activity-alias` of [MainActivity] in AndroidManifest.xml,
 * named [alias]; exactly one is enabled, [HandDrawn] by default.
 */
enum class AppIcon(val variant: LauncherIcon, val alias: String, val enabledByDefault: Boolean) {
    HandDrawn(LauncherIcon.HandDrawn, ".LauncherHandDrawn", enabledByDefault = true),
    Material(LauncherIcon.Material, ".LauncherMaterial", enabledByDefault = false),
}

/** Reads and switches the launcher icon. Launchers may take a moment to show the change. */
class AppIconSwitcher(context: Context) : LauncherIcons {
    private val packageName = context.packageName
    private val packageManager = context.packageManager

    val current: AppIcon
        get() = AppIcon.entries.firstOrNull(::isEnabled) ?: AppIcon.entries.first { it.enabledByDefault }

    override val variants: List<LauncherIcon> = AppIcon.entries.map { it.variant }

    override val selected: LauncherIcon
        get() = current.variant

    override fun select(icon: LauncherIcon) = select(AppIcon.entries.first { it.variant == icon })

    fun select(icon: AppIcon) {
        // Enable the new alias first, so the app never has no launcher entry.
        packageManager.setComponentEnabledSetting(component(icon), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (other in AppIcon.entries) {
            if (other != icon) {
                packageManager.setComponentEnabledSetting(component(other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }

    private fun isEnabled(icon: AppIcon): Boolean = when (packageManager.getComponentEnabledSetting(component(icon))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.enabledByDefault
        else -> false
    }

    // Alias names are relative to the namespace, which is not the application ID in every build.
    private fun component(icon: AppIcon) = ComponentName(packageName, MainActivity::class.java.name.substringBeforeLast('.') + icon.alias)
}
