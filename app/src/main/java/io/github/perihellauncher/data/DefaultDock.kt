// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import io.github.perihellauncher.core.DockPage

/**
 * The dock on first start: the phone's own default apps for calling, contacts,
 * messages, browsing and the camera, like the Lynx setup.
 */
object DefaultDock {
    fun build(context: Context, apps: List<LoadedApp>): DockPage {
        val pm = context.packageManager
        val personal = apps.filterNot { it.entry.isWorkProfile }
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        var page = DockPage.EMPTY
        intents.forEach { intent ->
            val pkg = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
                ?: return@forEach
            // "android" is the app chooser, shown when no default is set.
            if (pkg == "android") return@forEach
            personal.firstOrNull { it.component.packageName == pkg }?.let { page = page.withAdded(it.key) }
        }
        return page
    }
}
