// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.icons

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import io.github.perihellauncher.core.IconPackFilter
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** An installed icon pack. */
data class IconPackInfo(val packageName: String, val label: String)

/**
 * Icon packs: apps that ship icons for other apps, listed in an appfilter.xml file.
 * Perihel only reads that list and the drawables; it never runs code from the pack.
 */
object IconPacks {
    /** The intent actions icon packs declare so launchers can find them. */
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME",
    )

    private val cache = mutableMapOf<String, LoadedIconPack?>()

    /** Every installed icon pack, by name. */
    fun installed(context: Context): List<IconPackInfo> {
        val pm = context.packageManager
        return ACTIONS.flatMap { action ->
            pm.queryIntentActivities(Intent(action), PackageManager.MATCH_ALL)
        }
            .map { it.activityInfo.packageName }
            .distinct()
            .mapNotNull { pkg ->
                runCatching {
                    val app = pm.getApplicationInfo(pkg, 0)
                    IconPackInfo(pkg, pm.getApplicationLabel(app).toString())
                }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
    }

    /** The pack, read once and kept; null when it is not installed or cannot be read. */
    @Synchronized
    fun load(context: Context, packageName: String): LoadedIconPack? =
        cache.getOrPut(packageName) { runCatching { LoadedIconPack.read(context, packageName) }.getOrNull() }

    /** Forgets read packs, after a pack was installed, updated or removed. */
    @Synchronized
    fun forget(packageName: String? = null) {
        if (packageName == null) cache.clear() else cache.remove(packageName)
    }
}

/** An icon pack's list of apps and its drawables. */
class LoadedIconPack private constructor(
    val packageName: String,
    private val resources: Resources,
    /** "package/class" to drawable name. */
    private val filter: Map<String, String>,
    /** Every drawable name the pack offers, for picking one by hand. */
    val drawables: List<String>,
) {
    /** The pack's icon for this app, or null when the pack has none. */
    fun iconFor(component: ComponentName): Drawable? =
        filter["${component.packageName}/${component.className}"]?.let(::drawable)

    @SuppressLint("DiscouragedApi")
    fun drawable(name: String): Drawable? {
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return runCatching { resources.getDrawable(id, null) }.getOrNull()
    }

    companion object {
        @SuppressLint("DiscouragedApi")
        fun read(context: Context, packageName: String): LoadedIconPack? {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            val filter = linkedMapOf<String, String>()
            parse(context, resources, packageName, "appfilter") { parser ->
                if (parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    val app = component?.let(IconPackFilter::component)
                    if (app != null && !drawable.isNullOrBlank()) {
                        filter.putIfAbsent("${app.first}/${app.second}", drawable)
                    }
                }
            } || return null
            // Most packs also list their drawables for manual picking; otherwise use the filter.
            val listed = mutableListOf<String>()
            parse(context, resources, packageName, "drawable") { parser ->
                if (parser.name == "item") parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let(listed::add)
            }
            val drawables = (listed.ifEmpty { filter.values.toList() }).distinct()
            return LoadedIconPack(packageName, resources, filter, drawables)
        }

        /** Walks res/xml/[name].xml, or assets/[name].xml; false when the pack has neither. */
        @SuppressLint("DiscouragedApi")
        private fun parse(
            context: Context,
            resources: Resources,
            packageName: String,
            name: String,
            onTag: (XmlPullParser) -> Unit,
        ): Boolean {
            val id = resources.getIdentifier(name, "xml", packageName)
            if (id != 0) {
                resources.getXml(id).use { walk(it, onTag) }
                return true
            }
            val assets = runCatching { context.createPackageContext(packageName, 0).assets }.getOrNull() ?: return false
            val stream = runCatching { assets.open("$name.xml") }.getOrNull() ?: return false
            stream.use {
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(it, null)
                walk(parser, onTag)
            }
            return true
        }

        private fun walk(parser: XmlPullParser, onTag: (XmlPullParser) -> Unit) {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) onTag(parser)
                event = parser.next()
            }
        }
    }
}
