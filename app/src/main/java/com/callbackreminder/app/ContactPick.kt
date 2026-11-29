package com.callbackreminder.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.ContactsContract
import androidx.activity.result.ActivityResultLauncher

/**
 * 29 Nov (N13) The Contacts button opens the phone's own built-in Contacts app straight away, so no "Open with" popup
 * (Contacts, Contacts, TeraBox…) shows. Not found, or it fails: the normal Android popup, as before.
 */
object ContactPick {
    private fun base() = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    private fun builtIn(c: Context): Intent? = runCatching {
        val pm = c.packageManager
        val all = pm.queryIntentActivities(base(), 0).filter { (it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        val contacts = pm.resolveActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS), 0)?.activityInfo?.packageName
        val pick = all.firstOrNull { it.activityInfo.packageName == contacts } ?: all.firstOrNull()
        pick?.let { base().setClassName(it.activityInfo.packageName, it.activityInfo.name) }
    }.getOrNull()

    fun launch(c: Context, launcher: ActivityResultLauncher<Intent>) {
        val own = builtIn(c)
        if (own != null) try {
            launcher.launch(own)
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
        launcher.launch(base())
    }
}
