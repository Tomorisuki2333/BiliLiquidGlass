package io.github.tomorisuki2333.bililiquidglass.hook

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Version-agnostic structural reflection matchers for Bilibili's Legacy XML and Compose bottom bars.
 *
 * Avoids hardcoding R8-obfuscated class/method/field names (such as `TabHost.v`/`w`, `bag`/`zug`,
 * `mzo0`/`b9l`, `z7k`/`t8l`, `wpy0`/`py11`) that shift across Bilibili releases.
 */
internal object TabHookMatchers {

    private const val VIEW_CLASS_NAME = "android.view.View"
    private const val TAB_HOST_CLASS_NAME = "com.bilibili.lib.homepage.widget.TabHost"
    private const val WINDOW_AWARE_COMPOSE_SUFFIX = "WindowAwareComposeView"

    /**
     * `TabHost.w(View, int, boolean)` in 9.24.0 / `TabHost.v(View, int, boolean)` in 9.19.
     */
    fun isLegacyUpdateTabStateMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        return p.size == 3 &&
            p[0].name == VIEW_CLASS_NAME &&
            p[1] == Int::class.javaPrimitiveType &&
            p[2] == Boolean::class.javaPrimitiveType
    }

    /**
     * `TabHost.x(int, boolean)` in 9.24.0 / `TabHost.w(int, boolean)` in 9.19.
     */
    fun isLegacyProgrammaticSelectMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        return p.size == 2 &&
            p[0] == Int::class.javaPrimitiveType &&
            p[1] == Boolean::class.javaPrimitiveType
    }

    /**
     * `TabHost.q(int, View)` in 9.24.0 / `TabHost.p(int, View)` in 9.19.
     */
    fun isLegacyBindTabItemMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        return p.size == 2 &&
            p[0] == Int::class.javaPrimitiveType &&
            p[1].name == VIEW_CLASS_NAME
    }

    /**
     * `TabHost.setTabs(List)` and `TabHost.r(List)` (9.24.0) / `q(List)` (9.19).
     */
    fun isLegacyTabsListMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        return p.size == 1 && p[0] == List::class.java
    }

    /**
     * `TabHost.t(Garb, boolean)` (9.24.0) / `s(Garb, boolean)` (9.19), or 0-arg reset `s()`/`r()`.
     */
    fun isLegacyThemeUpdateMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        if (p.size == 2 &&
            p[0].name.endsWith("Garb") &&
            p[1] == Boolean::class.javaPrimitiveType
        ) {
            return true
        }
        return p.isEmpty() && !m.name.startsWith("on") && m.name.length <= 2
    }

    /**
     * `HomeTabPublishView.f(int, TabHost.h, TabHost)` and 0-arg style refresh `d()`.
     */
    fun isLegacyPublishHookMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        if (p.size == 3 &&
            p[0] == Int::class.javaPrimitiveType &&
            p[2].name == TAB_HOST_CLASS_NAME
        ) {
            return true
        }
        return p.isEmpty() && !m.name.startsWith("on") && m.name.length <= 2
    }

    /**
     * Finds the ViewBinding field on `BottomTabComponent` (or its superclass such as `e4f` / `aie`)
     * whose type holds a `WindowAwareComposeView` field (e.g. `zug` in 9.24.0, `bag` in 9.19).
     */
    fun findComposeBindingField(componentClass: Class<*>, componentInstance: Any? = null): Field? {
        var cur: Class<*>? = componentClass
        while (cur != null && cur != Any::class.java) {
            for (f in cur.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive) continue
                val typeName = f.type.name
                if (typeName.startsWith("java.") ||
                    typeName.startsWith("kotlin.") ||
                    typeName.startsWith("android.")
                ) {
                    continue
                }
                if (classHasWindowAwareComposeField(f.type)) {
                    f.isAccessible = true
                    return f
                }
                if (componentInstance != null && typeName.endsWith("ViewBinding")) {
                    f.isAccessible = true
                    val value = runCatching { f.get(componentInstance) }.getOrNull()
                    if (value != null && classHasWindowAwareComposeField(value.javaClass)) {
                        return f
                    }
                }
            }
            cur = cur.superclass
        }
        return null
    }

    fun classHasWindowAwareComposeField(clazz: Class<*>): Boolean {
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            if (cur.declaredFields.any { it.type.name.endsWith(WINDOW_AWARE_COMPOSE_SUFFIX) }) {
                return true
            }
            cur = cur.superclass
        }
        return false
    }

    /**
     * Matches the 17-parameter constructor of `BottomTabGarbUi` (`a9l` in 9.24.0):
     * `(long, boolean, long, long, boolean, String, List, List, long, long, boolean, boolean, long, long, long, String, String)`.
     */
    fun isBottomTabGarbUiConstructor(ctor: Constructor<*>): Boolean {
        val p = ctor.parameterTypes
        if (p.size != 17) return false
        val l = Long::class.javaPrimitiveType
        val b = Boolean::class.javaPrimitiveType
        val s = String::class.java
        val list = List::class.java
        return p[0] == l &&
            p[1] == b &&
            p[2] == l &&
            p[3] == l &&
            p[4] == b &&
            p[5] == s &&
            p[6] == list &&
            p[7] == list &&
            p[8] == l &&
            p[9] == l &&
            p[10] == b &&
            p[11] == b &&
            p[12] == l &&
            p[13] == l &&
            p[14] == l &&
            p[15] == s &&
            p[16] == s
    }

    /**
     * Resolves the `isSelected` boolean field on Compose bottom-tab item objects (e.g. `mlq0` / `i1o0`),
     * preferring verification against Kotlin's `toString()` (`isSelected=true/false`) and excluding `isPublish`.
     */
    fun resolveSelectedBooleanField(tabs: List<*>): Field? {
        val sample = tabs.firstOrNull { it != null } ?: return null
        val boolFields = sample.javaClass.declaredFields.filter {
            !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType
        }.onEach { it.isAccessible = true }
        if (boolFields.isEmpty()) return null

        // 1. Exact verification against `HomeBottomTabState(..., isSelected=..., ...)`.
        val expectedSelected = tabs.map { item ->
            val str = item?.let { runCatching { it.toString() }.getOrNull() }
            when {
                str == null -> null
                str.contains("isSelected=true") -> true
                str.contains("isSelected=false") -> false
                else -> null
            }
        }
        if (expectedSelected.none { it == null } && expectedSelected.count { it == true } == 1) {
            val exactMatches = boolFields.filter { f ->
                tabs.indices.all { i ->
                    val item = tabs[i]
                    item != null && runCatching { f.getBoolean(item) }.getOrNull() == expectedSelected[i]
                }
            }
            if (exactMatches.isNotEmpty()) {
                return exactMatches.firstOrNull { it.name == "e" } ?: exactMatches.first()
            }
        }

        // 2. Fallback when toString() is stripped: check well-known 'e', excluding any publish field.
        val publishField = resolvePublishBooleanField(tabs)
        val fieldE = boolFields.firstOrNull { it.name == "e" && it != publishField }
        if (fieldE != null && tabs.count { it != null && fieldE.getBoolean(it) } == 1) {
            return fieldE
        }

        // 3. General single-true scan excluding publish slot boolean.
        for (f in boolFields) {
            if (f == publishField) continue
            if (tabs.count { it != null && f.getBoolean(it) } == 1) {
                return f
            }
        }
        return null
    }

    /**
     * Resolves the `isPublish` boolean field on Compose bottom-tab item objects.
     */
    fun resolvePublishBooleanField(tabs: List<*>): Field? {
        val sample = tabs.firstOrNull { it != null } ?: return null
        val boolFields = sample.javaClass.declaredFields.filter {
            !Modifier.isStatic(it.modifiers) && it.type == Boolean::class.javaPrimitiveType
        }.onEach { it.isAccessible = true }
        if (boolFields.isEmpty()) return null

        val expectedPublish = tabs.map { item ->
            val str = item?.let { runCatching { it.toString() }.getOrNull() }
            when {
                str == null -> null
                str.contains("isPublish=true") -> true
                str.contains("isPublish=false") -> false
                else -> null
            }
        }
        if (expectedPublish.none { it == null } && expectedPublish.any { it == true }) {
            val exactMatches = boolFields.filter { f ->
                tabs.indices.all { i ->
                    val item = tabs[i]
                    item != null && runCatching { f.getBoolean(item) }.getOrNull() == expectedPublish[i]
                }
            }
            if (exactMatches.isNotEmpty()) {
                return exactMatches.firstOrNull { it.name == "n" } ?: exactMatches.first()
            }
        }
        return boolFields.firstOrNull { it.name == "n" }
    }

    /**
     * Matches `HomeFrameViewModel`'s single-arg action dispatcher (`F1(sle)` in 9.24.0 / `k1(...)` in 9.19).
     */
    fun isHomeViewModelDispatchActionMethod(m: Method): Boolean {
        if (Modifier.isStatic(m.modifiers) || m.returnType != Void.TYPE) return false
        val p = m.parameterTypes
        if (p.size != 1 || !p[0].isInterface) return false
        val pName = p[0].name
        if (pName.startsWith("java.") ||
            pName.startsWith("android.") ||
            pName.startsWith("androidx.") ||
            pName.startsWith("kotlin.") ||
            pName.startsWith("kotlinx.")
        ) {
            return false
        }
        return m.name.length <= 3 || m.name.contains("dispatch", ignoreCase = true)
    }
}
