package com.hajs.OneUIFoldUXenabler

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam
import de.robv.android.xposed.XC_MethodHook

class Spoofer : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: LoadPackageParam) {
        if (lpparam.packageName == null) return

        if (lpparam.packageName == "com.android.systemui") {
            hookSystemUiTaskbarDisplayType(lpparam)
        }

        try {
            val systemPropertiesClass = XposedHelpers.findClass("android.os.SystemProperties", lpparam.classLoader)

            // 기기 유형(ro.build.characteristics)은 태블릿으로 바꾸지 않는다.
            // 태스크바는 아래 플로팅 피처(SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR)만 켜서 활성화한다.

            // Hook boolean properties like SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR and force them to true
            val propHookBoolean = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                    if (key == "SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR") param.result = true
                    if (key == "SEC_FLOATING_FEATURE_SIP_CONFIG_FOLD_UX_VERSION") param.result = 81
                }
            }
            try {
                XposedHelpers.findAndHookMethod(systemPropertiesClass, "getBoolean", String::class.java, Boolean::class.javaPrimitiveType, propHookBoolean)
            } catch (t: Throwable) {}
        } catch (t: Throwable) {}

        try {
            val buildVersionClass = XposedHelpers.findClass("android.os.Build\$VERSION", lpparam.classLoader)
        } catch (t: Throwable) {}

        try {
            val semSystemPropertiesClass = XposedHelpers.findClass("android.os.SemSystemProperties", lpparam.classLoader)

            val semPropHookString = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                }
            }
            XposedHelpers.findAndHookMethod(semSystemPropertiesClass, "get", String::class.java, semPropHookString)
            XposedHelpers.findAndHookMethod(semSystemPropertiesClass, "get", String::class.java, String::class.java, semPropHookString)

            val semPropHookInt = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                }
            }
            XposedHelpers.findAndHookMethod(semSystemPropertiesClass, "getInt", String::class.java, Int::class.javaPrimitiveType, semPropHookInt)

            // Hook boolean properties on SemSystemProperties as well
            val semPropHookBoolean = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                    if (key == "SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR") param.result = true
                }
            }
            try {
                XposedHelpers.findAndHookMethod(semSystemPropertiesClass, "getBoolean", String::class.java, Boolean::class.javaPrimitiveType, semPropHookBoolean)
            } catch (t: Throwable) {}
        } catch (t: Throwable) {}

        // Additionally hook the SemFloatingFeature class used by SystemUI (com.samsung.android.feature.SemFloatingFeature)
        try {
            val semFloatingFeatureClass = XposedHelpers.findClass("com.samsung.android.feature.SemFloatingFeature", lpparam.classLoader)

            val semFloatingHookNoDefault = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                    if (key == "SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR") param.result = true
                }
            }
            // getBoolean(String)
            XposedHelpers.findAndHookMethod(semFloatingFeatureClass, "getBoolean", String::class.java, semFloatingHookNoDefault)

            val semFloatingHookWithDefault = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val key = param.args[0] as? String ?: return
                    if (key == "SEC_FLOATING_FEATURE_LAUNCHER_SUPPORT_TASKBAR") param.result = true
                }
            }
            // getBoolean(String, boolean)
            try {
                XposedHelpers.findAndHookMethod(semFloatingFeatureClass, "getBoolean", String::class.java, Boolean::class.javaPrimitiveType, semFloatingHookWithDefault)
            } catch (t: Throwable) {}
        } catch (t: Throwable) {}
    }

    /**
     * SystemUI 의 태스크바 상태 계산(NavBarStateManagerImpl.getTaskBarState)은
     * `configuration.semDisplayDeviceType == 0`(메인 화면) 이거나 태블릿일 때만 태스크바를 허용한다.
     * 바형 폰의 메인 화면이 커버 화면(0 이 아님)으로 판정되면 태스크바가 막히므로,
     * 이 계산이 실행되는 동안에만 값을 0 으로 바꿨다가 되돌린다. (기기 유형은 건드리지 않음)
     */
    private fun hookSystemUiTaskbarDisplayType(lpparam: LoadPackageParam) {
        try {
            val cls = XposedHelpers.findClass(
                "com.android.systemui.navigationbar.store.NavBarStateManagerImpl", lpparam.classLoader)
            val cfgField = android.content.res.Configuration::class.java.getField("semDisplayDeviceType")

            var lastLogged: Any? = null
            val hook = object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        var c: Class<*>? = param.thisObject.javaClass
                        var ctxField: java.lang.reflect.Field? = null
                        while (c != null && ctxField == null) {
                            ctxField = try { c.getDeclaredField("context") } catch (t: Throwable) { null }
                            c = c.superclass
                        }
                        ctxField ?: return
                        ctxField.isAccessible = true
                        val ctx = ctxField.get(param.thisObject) as? android.content.Context ?: return
                        val cfg = ctx.resources.configuration
                        val old = cfgField.getInt(cfg)
                        if (old != 0) {
                            cfgField.setInt(cfg, 0)
                            param.setObjectExtra("cfg", cfg)
                            param.setObjectExtra("old", old)
                        }
                    } catch (t: Throwable) {}
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        // 처음 한 번만 태스크바 사용(task_bar) 설정을 켠다. 이후에는 사용자가 설정에서 끄면 그대로 둔다.
                        enableTaskbarOnce(param.thisObject)
                        // 진단용: 0 = 없음, 1 = 전체 태스크바, 2 = 앱스 버튼만(Semi). 값이 바뀔 때만 기록
                        val r = param.result
                        if (r != lastLogged) {
                            lastLogged = r
                            de.robv.android.xposed.XposedBridge.log("[FoldUX] ${param.method.name} -> $r")
                        }
                    } catch (t: Throwable) {}
                    try {
                        val cfg = param.getObjectExtra("cfg") as? android.content.res.Configuration ?: return
                        val old = param.getObjectExtra("old") as? Int ?: return
                        cfgField.setInt(cfg, old)
                    } catch (t: Throwable) {}
                }
            }
            de.robv.android.xposed.XposedBridge.hookAllMethods(cls, "getTaskBarState", hook)
            de.robv.android.xposed.XposedBridge.hookAllMethods(cls, "isTaskBarEnabled", hook)
        } catch (t: Throwable) {}
    }

    private var enabledChecked = false

    /**
     * 앱스 버튼만 나오는 Semi 상태(2)는 Global `task_bar` 가 0 일 때 나온다.
     * 모듈이 처음 적용될 때 한 번만 1 로 바꾸고 표시(foldux_taskbar_enabled)를 남겨 다시는 건드리지 않는다.
     */
    private fun enableTaskbarOnce(manager: Any) {
        if (enabledChecked) return
        enabledChecked = true
        try {
            var c: Class<*>? = manager.javaClass
            var ctxField: java.lang.reflect.Field? = null
            while (c != null && ctxField == null) {
                ctxField = try { c.getDeclaredField("context") } catch (t: Throwable) { null }
                c = c.superclass
            }
            ctxField ?: return
            ctxField.isAccessible = true
            val ctx = ctxField.get(manager) as? android.content.Context ?: return
            val cr = ctx.contentResolver
            if (android.provider.Settings.Global.getInt(cr, "foldux_taskbar_enabled", 0) == 1) return
            android.provider.Settings.Global.putInt(cr, "foldux_taskbar_enabled", 1)
            if (android.provider.Settings.Global.getInt(cr, "task_bar", 0) != 1) {
                android.provider.Settings.Global.putInt(cr, "task_bar", 1)
                de.robv.android.xposed.XposedBridge.log("[FoldUX] task_bar was off -> set to 1 (once)")
            }
        } catch (t: Throwable) {
            de.robv.android.xposed.XposedBridge.log("[FoldUX] enableTaskbarOnce failed: $t")
        }
    }
}
