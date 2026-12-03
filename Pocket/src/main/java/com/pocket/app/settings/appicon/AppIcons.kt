package com.pocket.app.settings.appicon

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import com.ideashower.readitlater.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AppIcons
@Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val automatic = AppIconOption(
        ComponentName(context, "com.ideashower.readitlater.activity.AppCacheCheckActivity"),
        label = R.string.setting_app_icon_squircle,
        description = "Squircle Logo",
    )

    val all = listOf(
        automatic,
        AppIconOption(
            ComponentName(context, "com.pocket.app.CircleLogoActivity"),
            label = R.string.setting_app_icon_circle,
            description = "Circle Logo",
        )
    )

    var current: AppIconOption
        get() {
            val resolved = context.packageManager
                .resolveActivity(Intent(Intent.ACTION_MAIN).setPackage(context.packageName), 0)
                ?.activityInfo?.name
            return all.firstOrNull { it.componentName.className == resolved } ?: automatic
        }
        set(value) {
            val pm = context.packageManager
            for (option in all) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        option.componentName,
                        if (option.componentName.className == value.componentName.className)
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        else
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }

    @SuppressLint("InlinedApi")
    fun loadIcon(option: AppIconOption): Drawable? {
        return runCatching {
            context.packageManager.getActivityInfo(option.componentName, PackageManager.MATCH_DISABLED_COMPONENTS)
                .loadIcon(context.packageManager)
        }.getOrNull() ?: AppCompatResources.getDrawable(
            context,
            if (option.componentName.className.contains("Circle")) R.mipmap.ic_zubon_circle else R.mipmap.ic_zubon_squircle
        )
    }
}

data class AppIconOption(
    val componentName: ComponentName,
    @StringRes val label: Int,
    val description: String,
)
