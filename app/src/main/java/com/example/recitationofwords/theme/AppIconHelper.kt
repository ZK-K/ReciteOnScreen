package com.example.recitationofwords.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object AppIconHelper {
    fun changeAppIcon(context: Context, themeKey: String) {
        try {
            val pm = context.packageManager
            val aliasMap = mapOf(
                "coral" to "com.example.recitationofwords.MainActivityCoral",
                "blue" to "com.example.recitationofwords.MainActivityBlue",
                "green" to "com.example.recitationofwords.MainActivityGreen",
                "pink" to "com.example.recitationofwords.MainActivityPink",
                "purple" to "com.example.recitationofwords.MainActivityPurple"
            )
            val targetAlias = aliasMap[themeKey] ?: "com.example.recitationofwords.MainActivityCoral"
            val targetComponent = ComponentName(context, targetAlias)

            // 检查目标 Component 是否已经是 ENABLED 状态，防止重复操作
            val currentState = pm.getComponentEnabledSetting(targetComponent)
            if (currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return
            }

            // 1. 优先启用目标 activity-alias
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // 2. 再依次禁用其他未选中的 activity-alias
            aliasMap.values.forEach { alias ->
                if (alias != targetAlias) {
                    val comp = ComponentName(context, alias)
                    val state = pm.getComponentEnabledSetting(comp)
                    if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            comp,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
