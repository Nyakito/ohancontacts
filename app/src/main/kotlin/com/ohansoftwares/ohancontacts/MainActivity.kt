package com.ohansoftwares.ohancontacts

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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

class MainActivity : ComponentActivity() {
    private lateinit var model: Model
    private var allowed by mutableStateOf(false)
    private var refused by mutableStateOf(false)
    private var demo = false

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = has(Manifest.permission.READ_CONTACTS)
        refused = !allowed
        if (allowed) model.start()
    }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // Debug builds only: `--ez demo true` shows made-up people, for screenshots.
        demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)
        model = Model(applicationContext, if (demo) DemoContacts() else PhoneContacts(applicationContext), lifecycleScope)
        allowed = demo || has(Manifest.permission.READ_CONTACTS)
        if (allowed) model.start() else request()
        setContent { if (allowed) App(model) else Permission(refused, ::request) }
        opened(intent)
    }

    // A .vcf opened from a files app, a chat or an email lands here.
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); opened(intent) }

    private fun opened(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        intent.data?.let(model::peek)
    }

    private fun request() {
        if (refused && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            return
        }
        ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
    }

    override fun onResume() {
        super.onResume()
        if (!allowed && has(Manifest.permission.READ_CONTACTS)) { allowed = true; model.start() } else if (allowed) model.reload()
    }

    override fun onDestroy() { super.onDestroy(); model.stop() }
}
