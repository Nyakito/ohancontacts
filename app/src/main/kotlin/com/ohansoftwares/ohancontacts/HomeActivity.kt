package com.ohansoftwares.ohancontacts

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import com.ohansoftwares.ohancontacts.core.Draft
import com.ohansoftwares.ohancontacts.core.Email
import com.ohansoftwares.ohancontacts.core.Phone
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.ohansoftwares.ohancontacts.ui.App
import com.ohansoftwares.ohancontacts.ui.Permission

class HomeActivity : ComponentActivity() {
    private lateinit var model: Model
    private var allowed by mutableStateOf(false)
    private var refused by mutableStateOf(false)
    private var demo = false

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = has(Manifest.permission.READ_CONTACTS)
        refused = !allowed
        if (allowed) model.start()
    }

    private var notifyThen: ((Boolean) -> Unit)? = null
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> notifyThen?.invoke(ok); notifyThen = null }

    /** Asks for notifications on Android 13 and up, then says whether we may post. */
    private fun notifications(then: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)) { then(true); return }
        notifyThen = then
        askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // Debug builds only: `--ez demo true` shows made-up people, for screenshots.
        demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)
        // Debug builds only: `--ez widget true` shows the widget with made-up favourites, for screenshots.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("widget", false)) { widgetPreview(); return }
        // Debug builds only: `--ez demo true --ez remind true` posts today's demo birthday notes now.
        if (demo && intent.getBooleanExtra("remind", false)) kotlin.concurrent.thread { Reminders.remind(applicationContext, DemoContacts().load()) }
        model = Model(applicationContext, if (demo) DemoContacts(cacheDir) else PhoneContacts(applicationContext), lifecycleScope)
        allowed = demo || has(Manifest.permission.READ_CONTACTS)
        if (allowed) model.start() else request()
        setContent { if (allowed) App(model, askNotify = ::notifications) else Permission(refused, ::request) }
        // Tells Android when the list is really on screen, not just the first frame.
        if (allowed) lifecycleScope.launch { snapshotFlow { model.loaded }.first { it }; reportFullyDrawn() }
        opened(intent)
        Reminders.sync(this)
    }

    // A .vcf opened from a files app, a chat or an email lands here.
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); opened(intent) }

    private fun opened(intent: Intent?) {
        if (intent?.action == SHOW) { model.show(intent.getLongExtra("id", -1), intent.getStringExtra("lookup").orEmpty()); return }
        val data = intent?.data
        when (intent?.action) {
            // The dialer's Create new contact, with the number (and maybe a name) filled in.
            Intent.ACTION_INSERT -> {
                val x = intent.extras
                model.asked = Draft(
                    name = x?.getString(ContactsContract.Intents.Insert.NAME).orEmpty(),
                    phones = listOf(Phone(x?.getString(ContactsContract.Intents.Insert.PHONE).orEmpty())),
                    emails = listOfNotNull(x?.getString(ContactsContract.Intents.Insert.EMAIL)?.let { Email(it) }),
                )
            }
            // A contact tapped in the dialer, messages or a call log opens on their page.
            Intent.ACTION_VIEW, Intent.ACTION_EDIT, ContactsContract.QuickContact.ACTION_QUICK_CONTACT, "com.android.contacts.action.QUICK_CONTACT" ->
                if (data?.authority == ContactsContract.AUTHORITY) model.show(data) else if (intent.action == Intent.ACTION_VIEW) data?.let(model::peek)
        }
    }

    private fun request() {
        if (refused && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            return
        }
        ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
    }

    private fun widgetPreview() {
        val me = this
        val d = resources.displayMetrics.density
        val favs = DemoContacts().load().filter { it.starred && it.phones.isNotEmpty() }
        val frame = android.widget.FrameLayout(me).apply { setBackgroundColor(0xFF3A3A3D.toInt()) }
        val column = android.widget.LinearLayout(me).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding((16 * d).toInt(), (220 * d).toInt(), (16 * d).toInt(), 0) }
        column.addView(Favourites.build(me, favs).apply(me, column), android.widget.LinearLayout.LayoutParams(-1, -2))
        column.addView(Favourites.build(me, favs.take(3)).apply(me, column), android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = (20 * d).toInt() })
        frame.addView(column)
        setContentView(frame)
    }

    private var fresh = true

    override fun onResume() {
        super.onResume()
        if (!::model.isInitialized) return
        // onCreate has just started a load: a second one now would only compete with it.
        if (!allowed && has(Manifest.permission.READ_CONTACTS)) { allowed = true; model.start() } else if (allowed && !fresh) model.reload()
        fresh = false
        model.recheck()
    }

    override fun onDestroy() { super.onDestroy(); if (::model.isInitialized) model.stop() }

    companion object { const val SHOW = "com.ohansoftwares.ohancontacts.SHOW" }

    override fun onStop() {
        super.onStop()
        // The favourites' shortcuts belonged to the old name's alias: write them again.
        if (!isChangingConfigurations && AppName.apply(this) && ::model.isInitialized) {
            getSharedPreferences("contacts", MODE_PRIVATE).edit().remove("shortcuts").apply()
            if (allowed && !demo) model.people.let { list -> kotlin.concurrent.thread { runCatching { Favourites.shortcuts(applicationContext, list) } } }
        }
    }
}
