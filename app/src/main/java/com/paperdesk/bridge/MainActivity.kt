package com.paperdesk.bridge

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var permissionStatusText: TextView
    private lateinit var allowedAppsSummaryText: TextView
    private lateinit var statusFeedbackText: TextView

    private lateinit var tabBridgeBtn: Button
    private lateinit var tabSettingsBtn: Button
    private lateinit var bridgeTabView: ScrollView
    private lateinit var settingsTabView: LinearLayout
    private lateinit var settingsUrlText: TextView
    private lateinit var settingsMessageText: TextView
    private lateinit var settingsRetryBtn: Button
    private lateinit var settingsWebView: WebView
    private lateinit var ipInput: EditText
    private lateinit var portInput: EditText
    private lateinit var tokenInput: EditText

    private var activeTab: String = "bridge"
    private var settingsLoadedUrl: String = ""
    private var settingsHasError: Boolean = false
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val cb = fileUploadCallback
            fileUploadCallback = null
            if (cb == null) return@registerForActivityResult
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                val uri = data?.data
                if (uri != null) {
                    cb.onReceiveValue(arrayOf(uri))
                } else {
                    val clip = data?.clipData
                    if (clip != null && clip.itemCount > 0) {
                        val uris = Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
                        cb.onReceiveValue(uris)
                    } else {
                        cb.onReceiveValue(null)
                    }
                }
            } else {
                cb.onReceiveValue(null)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()
        val gap = (10 * dp).toInt()
        val smallPad = (10 * dp).toInt()

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top 2-Tab Navigation Bar: Bridge & Alerts | Kindle Settings
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(smallPad, smallPad / 2, smallPad, smallPad / 2)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        tabBridgeBtn = Button(this).apply {
            text = "Bridge & Alerts"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, smallPad / 2, 0)
            }
            setOnClickListener { switchTab("bridge") }
        }
        tabSettingsBtn = Button(this).apply {
            text = "Kindle Settings"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(smallPad / 2, 0, 0, 0)
            }
            setOnClickListener {
                saveConnectionFieldsIfValid(showError = false)
                switchTab("settings")
            }
        }
        tabBar.addView(tabBridgeBtn)
        tabBar.addView(tabSettingsBtn)
        shell.addView(tabBar)

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // TAB 1: Notifications & Local Wi-Fi Bridge
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun addHeading(text: String) {
            root.addView(TextView(this).apply {
                this.text = text
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, gap, 0, gap / 2)
            })
        }

        fun addSubtext(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 13f
            setPadding(0, 0, 0, gap)
            root.addView(this)
        }

        addHeading("PaperDesk Local Wi-Fi Bridge")
        addSubtext(
            "100% open-source, zero analytics, zero internet traffic. " +
                "Forwards allowed notifications and opens all Kindle settings directly over your private home Wi-Fi."
        )

        permissionStatusText = addSubtext("")
        val permButton = Button(this).apply {
            text = "Open Android Notification Access"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        root.addView(permButton)

        val enabledSwitch = Switch(this).apply {
            text = "Enable Notification Forwarding"
            isChecked = PrefsStore.isEnabled(this@MainActivity)
            setPadding(0, gap, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setEnabled(this@MainActivity, checked)
            }
        }
        root.addView(enabledSwitch)

        val otpSwitch = Switch(this).apply {
            text = "Auto-Block OTP, 2FA & Banking Alerts"
            isChecked = PrefsStore.isBlockOtp(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setBlockOtp(this@MainActivity, checked)
            }
        }
        root.addView(otpSwitch)

        val wifiSwitch = Switch(this).apply {
            text = "Home Wi-Fi Only (Never Run on Mobile Data)"
            isChecked = PrefsStore.isWifiOnly(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setWifiOnly(this@MainActivity, checked)
            }
        }
        root.addView(wifiSwitch)

        val callSwitch = Switch(this).apply {
            text = "Incoming Phone Call Big Overlay (Auto-Clears)"
            isChecked = PrefsStore.isForwardCalls(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setForwardCalls(this@MainActivity, checked)
            }
        }
        root.addView(callSwitch)

        val meetingSwitch = Switch(this).apply {
            text = "Meeting Reminder Popup (Starting in 5 min)"
            isChecked = PrefsStore.isForwardMeetings(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setForwardMeetings(this@MainActivity, checked)
            }
        }
        root.addView(meetingSwitch)

        val mediaSwitch = Switch(this).apply {
            text = "Now Playing Music / Podcast + Prev/Next Controls"
            isChecked = PrefsStore.isSyncMedia(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setSyncMedia(this@MainActivity, checked)
            }
        }
        root.addView(mediaSwitch)

        val batterySwitch = Switch(this).apply {
            text = "Sync Phone Battery & Charging Alerts (100% / Low)"
            isChecked = PrefsStore.isSyncPhoneBattery(this@MainActivity)
            setPadding(0, gap / 2, 0, gap / 2)
            setOnCheckedChangeListener { _, checked ->
                PrefsStore.setSyncPhoneBattery(this@MainActivity, checked)
            }
        }
        root.addView(batterySwitch)

        val calendarSwitch = Switch(this).apply {
            text = "Sync Today's Calendar Agenda (Optional)"
            isChecked = PrefsStore.isSyncCalendar(this@MainActivity)
            setPadding(0, gap / 2, 0, gap)
            setOnCheckedChangeListener { _, checked ->
                if (checked && ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.READ_CALENDAR
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(Manifest.permission.READ_CALENDAR),
                        1002
                    )
                }
                PrefsStore.setSyncCalendar(this@MainActivity, checked)
            }
        }
        root.addView(calendarSwitch)

        addHeading("Kindle Connection")
        ipInput = EditText(this).apply {
            hint = "Kindle Local IP (e.g. 192.168.1.45)"
            setText(PrefsStore.getKindleIp(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        root.addView(ipInput)

        portInput = EditText(this).apply {
            hint = "Port (default 8088)"
            setText(PrefsStore.getKindlePort(this@MainActivity).toString())
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        root.addView(portInput)

        tokenInput = EditText(this).apply {
            hint = "Pairing Token (pd_...)"
            setText(PrefsStore.getToken(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        root.addView(tokenInput)

        statusFeedbackText = addSubtext("")

        val saveBtn = Button(this).apply {
            text = "Save Kindle Connection"
            setOnClickListener { saveConnectionFieldsIfValid(showError = true) }
        }
        root.addView(saveBtn)

        val openSettingsBtn = Button(this).apply {
            text = "Open Full Kindle Settings"
            setOnClickListener {
                if (saveConnectionFieldsIfValid(showError = true)) {
                    switchTab("settings")
                }
            }
        }
        root.addView(openSettingsBtn)

        val testBtn = Button(this).apply {
            text = "Send Test Alert to Kindle"
            setOnClickListener {
                val ip = ipInput.text.toString().trim()
                val p = portInput.text.toString().trim().toIntOrNull() ?: PrefsStore.DEFAULT_PORT
                val tok = tokenInput.text.toString().trim()
                PrefsStore.setKindleIp(this@MainActivity, ip)
                PrefsStore.setKindlePort(this@MainActivity, p)
                PrefsStore.setToken(this@MainActivity, tok)
                statusFeedbackText.text = "Sending test alert over local Wi-Fi..."
                ioExecutor.execute {
                    val res = LanGuard.postNotificationToKindle(
                        ip = ip,
                        port = p,
                        token = tok,
                        appName = "PaperDesk Bridge",
                        title = "Android Connected",
                        body = "Local Wi-Fi notifications are working!"
                    )
                    runOnUiThread {
                        statusFeedbackText.text = res.message
                    }
                }
            }
        }
        root.addView(testBtn)

        addHeading("Allowed Apps (Explicit Allowlist)")
        allowedAppsSummaryText = addSubtext("")
        val pickAppsBtn = Button(this).apply {
            text = "Choose Allowed Apps"
            setOnClickListener { openAppPickerDialog() }
        }
        root.addView(pickAppsBtn)

        bridgeTabView = ScrollView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(root)
        }
        contentFrame.addView(bridgeTabView)

        // TAB 2: Embedded Kindle Settings (Local LAN WebView locked to Kindle IP:Port)
        settingsTabView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#E2E8F0"))
            setPadding(smallPad, smallPad / 2, smallPad, smallPad / 2)
        }
        settingsUrlText = TextView(this).apply {
            text = "Kindle Settings"
            textSize = 12f
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            isSingleLine = true
        }
        val reloadBtn = Button(this).apply {
            text = "Reload"
            isAllCaps = false
            setOnClickListener { loadKindleSettingsPage(forceReload = true) }
        }
        toolbar.addView(settingsUrlText)
        toolbar.addView(reloadBtn)
        settingsTabView.addView(toolbar)

        val noticeRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, gap, pad, gap)
            setBackgroundColor(Color.parseColor("#FEF3C7"))
            visibility = View.GONE
        }
        settingsMessageText = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#78350F"))
        }
        settingsRetryBtn = Button(this).apply {
            text = "Retry Connection"
            isAllCaps = false
            setOnClickListener { loadKindleSettingsPage(forceReload = true) }
        }
        noticeRow.addView(settingsMessageText)
        noticeRow.addView(settingsRetryBtn)
        settingsTabView.addView(noticeRow)

        settingsWebView = createLockedKindleWebView(noticeRow)
        settingsTabView.addView(settingsWebView)

        contentFrame.addView(settingsTabView)
        shell.addView(contentFrame)

        setContentView(shell)
        updateTabStyles()
        refreshStatus()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeTab == "settings") {
                    if (settingsWebView.canGoBack()) {
                        settingsWebView.goBack()
                    } else {
                        switchTab("bridge")
                    }
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createLockedKindleWebView(noticeRow: LinearLayout): WebView {
        return WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.builtInZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url ?: return true
                    val allowedIp = PrefsStore.getKindleIp(this@MainActivity)
                    val allowedPort = PrefsStore.getKindlePort(this@MainActivity)
                    val isSameKindle =
                        target.scheme == "http" &&
                            LanGuard.isPrivateLanIpv4(allowedIp) &&
                            target.host == allowedIp &&
                            (target.port == allowedPort || (target.port == -1 && allowedPort == 80))
                    if (isSameKindle) {
                        return false
                    }
                    runOnUiThread {
                        settingsMessageText.text =
                            "Blocked external link for privacy. Kindle Settings only connects to http://$allowedIp:$allowedPort on your home Wi-Fi."
                        noticeRow.visibility = View.VISIBLE
                    }
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!settingsHasError) {
                        noticeRow.visibility = View.GONE
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        settingsHasError = true
                        val ip = PrefsStore.getKindleIp(this@MainActivity)
                        val p = PrefsStore.getKindlePort(this@MainActivity)
                        runOnUiThread {
                            settingsMessageText.text =
                                "Could not reach Kindle Settings at http://$ip:$p. Make sure PaperDesk is open and awake on your Kindle and both devices share the same home Wi-Fi."
                            noticeRow.visibility = View.VISIBLE
                        }
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    return try {
                        val intent = fileChooserParams?.createIntent()
                            ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "image/*"
                            }
                        fileChooserLauncher.launch(intent)
                        true
                    } catch (_: Exception) {
                        fileUploadCallback = null
                        false
                    }
                }
            }
        }
    }

    private fun saveConnectionFieldsIfValid(showError: Boolean): Boolean {
        val ip = ipInput.text.toString().trim()
        val p = portInput.text.toString().trim().toIntOrNull() ?: PrefsStore.DEFAULT_PORT
        val tok = tokenInput.text.toString().trim()
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            if (showError) {
                statusFeedbackText.text =
                    "Invalid IP: Must be a private LAN IP (192.168.x.x, 10.x.x.x, or 172.16-31.x.x)."
            }
            return false
        }
        PrefsStore.setKindleIp(this, ip)
        PrefsStore.setKindlePort(this, p)
        PrefsStore.setToken(this, tok)
        if (showError) {
            statusFeedbackText.text = "Saved! Kindle Settings & Alerts: http://$ip:$p"
        }
        return true
    }

    private fun switchTab(tab: String) {
        activeTab = tab
        updateTabStyles()
        if (tab == "bridge") {
            bridgeTabView.visibility = View.VISIBLE
            settingsTabView.visibility = View.GONE
            refreshStatus()
        } else {
            bridgeTabView.visibility = View.GONE
            settingsTabView.visibility = View.VISIBLE
            loadKindleSettingsPage(forceReload = false)
        }
    }

    private fun updateTabStyles() {
        val bridgeActive = (activeTab == "bridge")
        tabBridgeBtn.setBackgroundColor(Color.parseColor(if (bridgeActive) "#0EA5E9" else "#1E293B"))
        tabBridgeBtn.setTextColor(Color.WHITE)
        tabSettingsBtn.setBackgroundColor(Color.parseColor(if (!bridgeActive) "#0EA5E9" else "#1E293B"))
        tabSettingsBtn.setTextColor(Color.WHITE)
    }

    private fun loadKindleSettingsPage(forceReload: Boolean) {
        val noticeRow = settingsMessageText.parent as? LinearLayout
        val ip = PrefsStore.getKindleIp(this)
        val p = PrefsStore.getKindlePort(this)
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            settingsUrlText.text = "Kindle IP not set"
            settingsMessageText.text =
                "Enter your Kindle's private local Wi-Fi IP on the Bridge & Alerts tab and tap Save Kindle Connection first."
            noticeRow?.visibility = View.VISIBLE
            settingsRetryBtn.visibility = View.GONE
            return
        }
        if (PrefsStore.isWifiOnly(this) && !LanGuard.isOnWifi(this)) {
            settingsUrlText.text = "http://$ip:$p"
            settingsMessageText.text =
                "Connect your phone to Home Wi-Fi to load Kindle Settings (Wi-Fi Only mode is enabled)."
            noticeRow?.visibility = View.VISIBLE
            settingsRetryBtn.visibility = View.VISIBLE
            return
        }
        settingsRetryBtn.visibility = View.VISIBLE
        val baseUrl = "http://$ip:$p"
        settingsUrlText.text = baseUrl
        if (forceReload || settingsLoadedUrl != baseUrl || settingsHasError) {
            settingsHasError = false
            settingsLoadedUrl = baseUrl
            noticeRow?.visibility = View.GONE
            settingsWebView.loadUrl("$baseUrl/?t=${System.currentTimeMillis()}")
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        fileUploadCallback?.onReceiveValue(null)
        fileUploadCallback = null
        try {
            settingsWebView.stopLoading()
            settingsWebView.destroy()
        } catch (_: Exception) {
        }
        super.onDestroy()
        ioExecutor.shutdownNow()
    }

    private fun hasNotificationListenerPermission(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?: return false
        return enabled.contains(packageName)
    }

    private fun refreshStatus() {
        val granted = hasNotificationListenerPermission()
        permissionStatusText.text = if (granted) {
            "Notification Access: GRANTED"
        } else {
            "Notification Access: NOT GRANTED — tap the button below and enable PaperDesk Bridge."
        }
        val count = PrefsStore.getAllowedPackages(this).size
        allowedAppsSummaryText.text = if (count == 0) {
            "0 apps selected. Nothing is forwarded until you pick specific apps below."
        } else {
            "$count app(s) allowed to forward notifications to your Kindle."
        }
    }

    private fun openAppPickerDialog() {
        val pm = packageManager
        val installed = pm.getInstalledApplications(0)
            .filter { ai ->
                ai.packageName != packageName &&
                    (pm.getLaunchIntentForPackage(ai.packageName) != null ||
                        (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
            }
            .map { ai ->
                val label = pm.getApplicationLabel(ai).toString()
                Pair(label, ai.packageName)
            }
            .sortedBy { it.first.lowercase() }

        val currentAllowed = PrefsStore.getAllowedPackages(this).toMutableSet()
        val labels = installed.map { "${it.first} (${it.second})" }.toTypedArray()
        val checked = BooleanArray(installed.size) { idx ->
            currentAllowed.contains(installed[idx].second)
        }

        AlertDialog.Builder(this)
            .setTitle("Select Apps to Forward")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val pkg = installed[which].second
                if (isChecked) currentAllowed.add(pkg) else currentAllowed.remove(pkg)
            }
            .setPositiveButton("Save") { _, _ ->
                PrefsStore.setAllowedPackages(this, currentAllowed)
                refreshStatus()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
