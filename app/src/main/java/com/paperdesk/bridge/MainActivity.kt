package com.paperdesk.bridge

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var permissionBadgeText: TextView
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundedBox(
        fillHex: String,
        radiusDp: Float,
        strokeHex: String? = null,
        strokeWidthDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp * resources.displayMetrics.density
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) {
            setStroke(dp(strokeWidthDp), Color.parseColor(strokeHex))
        }
    }

    private fun makeCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBox("#FFFFFF", 14f, "#D6E0EC", 1)
        setPadding(dp(16), dp(14), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(12)
        }
    }

    private fun makeLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#334155"))
        setPadding(0, dp(8), 0, dp(4))
    }

    private fun makeInput(hintText: String, value: String, type: Int): EditText = EditText(this).apply {
        hint = hintText
        setText(value)
        inputType = type
        background = roundedBox("#F8FAFC", 10f, "#CBD5E1", 1)
        setTextColor(Color.parseColor("#0F172A"))
        setHintTextColor(Color.parseColor("#64748B"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        isSingleLine = true
        minHeight = dp(46)
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun makeButton(
        label: String,
        fillHex: String,
        textHex: String,
        strokeHex: String? = null,
        heightDp: Int = 44,
        textSizeSp: Float = 13.5f,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        stateListAnimator = null
        elevation = 0f
        background = roundedBox(fillHex, 10f, strokeHex, 1)
        setTextColor(Color.parseColor(textHex))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        setTypeface(null, Typeface.BOLD)
        minHeight = dp(heightDp)
        minimumHeight = dp(heightDp)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        setOnClickListener { onClick() }
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#E6EDF5"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            )
        })
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        label: String,
        initialValue: Boolean,
        isLast: Boolean = false,
        onToggle: (Boolean) -> Unit
    ) {
        val sw = Switch(this).apply {
            text = label
            isChecked = initialValue
            showText = false
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            switchPadding = dp(12)
            minHeight = dp(48)
            setPadding(0, dp(8), 0, dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        parent.addView(sw)
        if (!isLast) {
            addDivider(parent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B111E"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Safely pad around status bar, display cutout, gesture bar, and keyboard on Android 8-16
        ViewCompat.setOnApplyWindowInsetsListener(shell) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = if (ime.bottom > bars.bottom) ime.bottom else bars.bottom
            view.setPadding(bars.left, bars.top, bars.right, bottomInset)
            WindowInsetsCompat.CONSUMED
        }

        // Compact single top bar: Brand + 2-segment switcher (Alerts | Settings)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0B111E"))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val brandText = TextView(this).apply {
            text = "PaperDesk"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, dp(12), 0)
        }
        topBar.addView(brandText)

        val segmented = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedBox("#172033", 10f)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        tabBridgeBtn = Button(this).apply {
            text = "Alerts"
            isAllCaps = false
            stateListAnimator = null
            elevation = 0f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            minHeight = dp(34)
            minimumHeight = dp(34)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { switchTab("bridge") }
        }
        tabSettingsBtn = Button(this).apply {
            text = "Kindle Settings"
            isAllCaps = false
            stateListAnimator = null
            elevation = 0f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            minHeight = dp(34)
            minimumHeight = dp(34)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                saveConnectionFieldsIfValid(showError = false)
                switchTab("settings")
            }
        }
        segmented.addView(tabBridgeBtn)
        segmented.addView(tabSettingsBtn)
        topBar.addView(segmented)
        shell.addView(topBar)

        val contentFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#EEF2F7"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // TAB 1: Bridge & Alerts (clean mobile card layout)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }

        // Card 1: Notification Access
        val accessCard = makeCard()
        val accessHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        accessHead.addView(TextView(this).apply {
            text = "Notification Access"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        permissionBadgeText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
        }
        accessHead.addView(permissionBadgeText)
        accessCard.addView(accessHead)

        permissionStatusText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, dp(4), 0, dp(12))
        }
        accessCard.addView(permissionStatusText)
        accessCard.addView(
            makeButton(
                label = "Open Notification Access",
                fillHex = "#F1F5F9",
                textHex = "#0F172A",
                strokeHex = "#CBD5E1"
            ) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )
        root.addView(accessCard)

        // Card 2: Kindle Connection
        val connCard = makeCard()
        connCard.addView(TextView(this).apply {
            text = "Kindle Connection"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
        })
        connCard.addView(TextView(this).apply {
            text = "Home Wi-Fi only — zero analytics, zero internet traffic."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(2), 0, dp(6))
        })

        val ipPortRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val ipCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.68f).apply {
                marginEnd = dp(8)
            }
        }
        ipCol.addView(makeLabel("Kindle Local IP"))
        ipInput = makeInput(
            hintText = "192.168.1.45",
            value = PrefsStore.getKindleIp(this),
            type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        ipCol.addView(ipInput)

        val portCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.32f)
        }
        portCol.addView(makeLabel("Port"))
        portInput = makeInput(
            hintText = "8088",
            value = PrefsStore.getKindlePort(this).toString(),
            type = InputType.TYPE_CLASS_NUMBER
        )
        portCol.addView(portInput)
        ipPortRow.addView(ipCol)
        ipPortRow.addView(portCol)
        connCard.addView(ipPortRow)

        connCard.addView(makeLabel("Pairing Token"))
        tokenInput = makeInput(
            hintText = "pd_...",
            value = PrefsStore.getToken(this),
            type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        )
        connCard.addView(tokenInput)

        statusFeedbackText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#475569"))
            visibility = View.GONE
            setPadding(0, dp(8), 0, dp(2))
        }
        connCard.addView(statusFeedbackText)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }
        val saveBtn = makeButton(
            label = "Save",
            fillHex = "#F1F5F9",
            textHex = "#0F172A",
            strokeHex = "#CBD5E1"
        ) {
            saveConnectionFieldsIfValid(showError = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val testBtn = makeButton(
            label = "Test Alert",
            fillHex = "#EFF6FF",
            textHex = "#0B5CAD",
            strokeHex = "#BFDBFE"
        ) {
            if (!saveConnectionFieldsIfValid(showError = true)) return@makeButton
            val ip = PrefsStore.getKindleIp(this@MainActivity)
            val p = PrefsStore.getKindlePort(this@MainActivity)
            val tok = PrefsStore.getToken(this@MainActivity)
            showFeedback("Sending test alert over local Wi-Fi...", "#475569")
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
                    showFeedback(res.message, if (res.ok) "#047857" else "#B45309")
                }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        actionRow.addView(saveBtn)
        actionRow.addView(testBtn)
        connCard.addView(actionRow)

        val openSettingsBtn = makeButton(
            label = "Open Kindle Settings",
            fillHex = "#0B7EE6",
            textHex = "#FFFFFF",
            heightDp = 46
        ) {
            if (saveConnectionFieldsIfValid(showError = true)) {
                switchTab("settings")
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        connCard.addView(openSettingsBtn)
        root.addView(connCard)

        // Card 3: Forwarding & Sync Toggles
        val syncCard = makeCard()
        syncCard.addView(TextView(this).apply {
            text = "Forwarding & Sync"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, 0, 0, dp(4))
        })
        addSwitchRow(syncCard, "Forward phone notifications", PrefsStore.isEnabled(this)) {
            PrefsStore.setEnabled(this, it)
        }
        addSwitchRow(syncCard, "Block OTP, 2FA & banking alerts", PrefsStore.isBlockOtp(this)) {
            PrefsStore.setBlockOtp(this, it)
        }
        addSwitchRow(syncCard, "Home Wi-Fi only (no mobile data)", PrefsStore.isWifiOnly(this)) {
            PrefsStore.setWifiOnly(this, it)
        }
        addSwitchRow(syncCard, "Incoming call full-screen alert", PrefsStore.isForwardCalls(this)) {
            PrefsStore.setForwardCalls(this, it)
        }
        addSwitchRow(syncCard, "Meeting reminder popups (5 min before)", PrefsStore.isForwardMeetings(this)) {
            PrefsStore.setForwardMeetings(this, it)
        }
        addSwitchRow(syncCard, "Now Playing music & remote controls", PrefsStore.isSyncMedia(this)) {
            PrefsStore.setSyncMedia(this, it)
        }
        addSwitchRow(syncCard, "Sync phone battery & charging alerts", PrefsStore.isSyncPhoneBattery(this)) {
            PrefsStore.setSyncPhoneBattery(this, it)
        }
        addSwitchRow(syncCard, "Sync today's calendar agenda", PrefsStore.isSyncCalendar(this), isLast = true) { checked ->
            if (checked && ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_CALENDAR
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.READ_CALENDAR),
                    1002
                )
            }
            PrefsStore.setSyncCalendar(this, checked)
        }
        root.addView(syncCard)

        // Card 4: Allowed Apps Allowlist
        val appsCard = makeCard()
        appsCard.addView(TextView(this).apply {
            text = "Allowed Apps"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
        })
        allowedAppsSummaryText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, dp(4), 0, dp(12))
        }
        appsCard.addView(allowedAppsSummaryText)
        appsCard.addView(
            makeButton(
                label = "Choose Allowed Apps",
                fillHex = "#F1F5F9",
                textHex = "#0F172A",
                strokeHex = "#CBD5E1"
            ) {
                openAppPickerDialog()
            }
        )
        root.addView(appsCard)

        bridgeTabView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(root)
        }
        contentFrame.addView(bridgeTabView)

        // TAB 2: Embedded Kindle Settings (mobile-fitted WebView locked to Kindle IP:Port)
        settingsTabView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#EEF2F7"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        settingsUrlText = TextView(this).apply {
            text = "Kindle Settings"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#334155"))
            ellipsize = TextUtils.TruncateAt.END
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val reloadBtn = makeButton(
            label = "Reload",
            fillHex = "#EFF6FF",
            textHex = "#0B5CAD",
            strokeHex = "#BFDBFE",
            heightDp = 32,
            textSizeSp = 12f
        ) {
            loadKindleSettingsPage(forceReload = true)
        }
        toolbar.addView(settingsUrlText)
        toolbar.addView(reloadBtn)
        settingsTabView.addView(toolbar)
        settingsTabView.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#D6E0EC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            )
        })

        val noticeRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox("#FFFBEB", 12f, "#FCD34D", 1)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(12), dp(10), dp(12), dp(4))
            }
        }
        settingsMessageText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#78350F"))
        }
        settingsRetryBtn = makeButton(
            label = "Retry Connection",
            fillHex = "#B45309",
            textHex = "#FFFFFF",
            heightDp = 38,
            textSizeSp = 12.5f
        ) {
            loadKindleSettingsPage(forceReload = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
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

    private fun showFeedback(message: String, colorHex: String) {
        statusFeedbackText.text = message
        statusFeedbackText.setTextColor(Color.parseColor(colorHex))
        statusFeedbackText.visibility = View.VISIBLE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createLockedKindleWebView(noticeRow: LinearLayout): WebView {
        return WebView(this).apply {
            setBackgroundColor(Color.parseColor("#EEF2F7"))
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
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
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            // True 1:1 mobile viewport — prevents desktop 980px layout clipping & sideways swiping
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
            settings.textZoom = 100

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
                showFeedback(
                    "Invalid IP: Must be a private LAN IP (192.168.x.x, 10.x.x.x, or 172.16-31.x.x).",
                    "#B45309"
                )
            }
            return false
        }
        PrefsStore.setKindleIp(this, ip)
        PrefsStore.setKindlePort(this, p)
        PrefsStore.setToken(this, tok)
        if (showError) {
            showFeedback("Saved! Ready for http://$ip:$p", "#047857")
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
        tabBridgeBtn.background = roundedBox(if (bridgeActive) "#0B7EE6" else "#172033", 8f)
        tabBridgeBtn.setTextColor(Color.parseColor(if (bridgeActive) "#FFFFFF" else "#A8B8CF"))
        tabSettingsBtn.background = roundedBox(if (!bridgeActive) "#0B7EE6" else "#172033", 8f)
        tabSettingsBtn.setTextColor(Color.parseColor(if (!bridgeActive) "#FFFFFF" else "#A8B8CF"))
    }

    private fun loadKindleSettingsPage(forceReload: Boolean) {
        val noticeRow = settingsMessageText.parent as? LinearLayout
        val ip = PrefsStore.getKindleIp(this)
        val p = PrefsStore.getKindlePort(this)
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            settingsUrlText.text = "Kindle IP not set"
            settingsMessageText.text =
                "Enter your Kindle's private local Wi-Fi IP on the Alerts tab and tap Save first."
            noticeRow?.visibility = View.VISIBLE
            settingsRetryBtn.visibility = View.GONE
            return
        }
        if (PrefsStore.isWifiOnly(this) && !LanGuard.isOnWifi(this)) {
            settingsUrlText.text = "http://$ip:$p"
            settingsMessageText.text =
                "Connect your phone to Home Wi-Fi to load Kindle Settings (Wi-Fi only mode is enabled)."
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
        if (granted) {
            permissionBadgeText.text = "Enabled"
            permissionBadgeText.setTextColor(Color.parseColor("#047857"))
            permissionStatusText.text = "Ready to forward selected apps over your home Wi-Fi."
        } else {
            permissionBadgeText.text = "Action needed"
            permissionBadgeText.setTextColor(Color.parseColor("#B45309"))
            permissionStatusText.text = "Tap below and enable PaperDesk Bridge so alerts can be forwarded."
        }
        val count = PrefsStore.getAllowedPackages(this).size
        allowedAppsSummaryText.text = if (count == 0) {
            "0 apps selected. Nothing is forwarded until you choose specific apps."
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
