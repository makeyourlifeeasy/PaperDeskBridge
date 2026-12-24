package com.paperdesk.bridge

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()

    // Shared top tabs
    private lateinit var tabBridgeBtn: Button
    private lateinit var tabSettingsBtn: Button
    private lateinit var bridgeTabView: ScrollView
    private lateinit var settingsTabView: LinearLayout

    // Tab 1: Alerts & Bridge views
    private lateinit var permissionBadgeText: TextView
    private lateinit var permissionStatusText: TextView
    private lateinit var allowedAppsSummaryText: TextView
    private lateinit var statusFeedbackText: TextView
    private lateinit var ipInput: EditText
    private lateinit var portInput: EditText
    private lateinit var tokenInput: EditText

    // Tab 2: Native Kindle Settings views
    private lateinit var settingsSyncText: TextView
    private lateinit var settingsNoticeCard: LinearLayout
    private lateinit var settingsNoticeText: TextView
    private lateinit var settingsRetryBtn: Button
    private lateinit var settingsScrollView: ScrollView
    private val subTabBtns = mutableMapOf<String, Button>()
    private val subTabPanels = mutableMapOf<String, LinearLayout>()

    // Dynamic state bindings for Kindle settings
    private var activeTab: String = "bridge"
    private var activeSubTab: String = "clock"
    private var currentConfig: JSONObject = JSONObject()
    private var hasLoadedConfig: Boolean = false
    private var isSyncingUi: Boolean = false

    private val themeButtons = mutableMapOf<String, Button>()
    private val popupTimerButtons = mutableMapOf<Int, Button>()
    private val orientationButtons = mutableMapOf<String, Button>()
    private val tempUnitButtons = mutableMapOf<String, Button>()
    private val windUnitButtons = mutableMapOf<String, Button>()
    private val switchBinders = mutableMapOf<String, Switch>()
    private val valueBinders = mutableMapOf<String, TextView>()

    private lateinit var frontlightSeek: SeekBar
    private lateinit var frontlightValueText: TextView
    private lateinit var uiScaleSeek: SeekBar
    private lateinit var uiScaleValueText: TextView
    private lateinit var noteInput: EditText
    private lateinit var cityInput: EditText
    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText
    private lateinit var wellnessTextInput: EditText

    private val clockThemes = listOf(
        Pair("mountains", "Mountains"),
        Pair("celestial", "Celestial"),
        Pair("swiss", "Swiss Minimal"),
        Pair("braun", "Braun Desk"),
        Pair("stacked", "Stacked"),
        Pair("bauhaus", "Bauhaus"),
        Pair("hybrid", "Hybrid"),
        Pair("orbital", "Orbital"),
        Pair("wordclock", "Word Clock"),
        Pair("calendar", "Calendar"),
        Pair("artframe", "Art Frame"),
        Pair("radial", "StandBy Radial"),
        Pair("stackrings", "Material Stack"),
        Pair("calticks", "StandBy Cal"),
        Pair("bento", "Modular Bento"),
        Pair("scallop", "Pixel Scallop"),
        Pair("dotmatrix", "Dot Matrix"),
        Pair("utility", "Utility Dial")
    )

    private val clockFonts = listOf(
        Pair("geometric", "Geometric"),
        Pair("condensed", "Condensed"),
        Pair("mono", "Monospace"),
        Pair("serif", "Serif")
    )

    private val frameStyles = listOf(
        Pair("rounded", "Rounded"),
        Pair("swiss", "Swiss"),
        Pair("bookplate", "Bookplate")
    )

    private val panelNames = listOf(
        Pair("weather", "Weather"),
        Pair("calendar", "Calendar"),
        Pair("smarthome", "Smart Home"),
        Pair("printers", "3D Printers"),
        Pair("aqi", "Air Quality"),
        Pair("tasks", "Tasks"),
        Pair("focus", "Focus Timer"),
        Pair("quote", "Daily Quote"),
        Pair("habits", "Habits"),
        Pair("media", "Now Playing"),
        Pair("notifications", "Notifications")
    )

    private val popupTimerOptions = listOf(
        Pair(10, "10s"),
        Pair(15, "15s"),
        Pair(30, "30s"),
        Pair(60, "1 min"),
        Pair(120, "2 min"),
        Pair(300, "5 min")
    )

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

    private fun addCardTitle(card: LinearLayout, title: String, subtitle: String? = null) {
        card.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            if (subtitle == null) setPadding(0, 0, 0, dp(6))
        })
        if (subtitle != null) {
            card.addView(TextView(this).apply {
                text = subtitle
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(Color.parseColor("#64748B"))
                setPadding(0, dp(2), 0, dp(8))
            })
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
        textSizeSp: Float = 13f,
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
        setPadding(dp(10), dp(6), dp(10), dp(6))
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
        configKey: String? = null,
        onToggle: (Boolean) -> Unit
    ): Switch {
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
            setOnCheckedChangeListener { _, checked ->
                if (!isSyncingUi) {
                    onToggle(checked)
                }
            }
        }
        parent.addView(sw)
        if (configKey != null) {
            switchBinders[configKey] = sw
        }
        if (!isLast) {
            addDivider(parent)
        }
        return sw
    }

    private fun addPickerRow(
        parent: LinearLayout,
        label: String,
        configKey: String,
        initialDisplay: String,
        isLast: Boolean = false,
        onTap: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(0, dp(8), 0, dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onTap() }
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        })
        val valueView = TextView(this).apply {
            text = initialDisplay
            setTextColor(Color.parseColor("#0B5CAD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            background = roundedBox("#EFF6FF", 8f, "#BFDBFE", 1)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        valueBinders[configKey] = valueView
        row.addView(valueView)
        parent.addView(row)
        if (!isLast) {
            addDivider(parent)
        }
    }

    private fun addButtonGrid(
        parent: LinearLayout,
        cols: Int,
        buttons: List<Button>,
        bottomGapDp: Int = 0
    ) {
        var idx = 0
        while (idx < buttons.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = if (idx + cols < buttons.size) dp(8) else dp(bottomGapDp)
                }
            }
            for (c in 0 until cols) {
                if (idx < buttons.size) {
                    val btn = buttons[idx]
                    btn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (c < cols - 1) marginEnd = dp(8)
                    }
                    row.addView(btn)
                    idx++
                } else {
                    row.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
            }
            parent.addView(row)
        }
    }

    private fun makeSegmentedPair(
        options: List<Pair<String, String>>,
        store: MutableMap<String, Button>,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedBox("#EEF2F7", 10f, "#D6E0EC", 1)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        options.forEach { (key, label) ->
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                stateListAnimator = null
                elevation = 0f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
                minHeight = dp(36)
                minimumHeight = dp(36)
                setPadding(dp(6), dp(4), dp(6), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onSelect(key) }
            }
            store[key] = btn
            wrap.addView(btn)
        }
        return wrap
    }

    private fun showChoiceDialog(
        title: String,
        labels: Array<String>,
        currentIndex: Int,
        onChosen: (Int) -> Unit
    ) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                dialog.dismiss()
                onChosen(which)
            }
            .setNegativeButton("Cancel", null)
            .show()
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

        ViewCompat.setOnApplyWindowInsetsListener(shell) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = if (ime.bottom > bars.bottom) ime.bottom else bars.bottom
            view.setPadding(bars.left, bars.top, bars.right, bottomInset)
            WindowInsetsCompat.CONSUMED
        }

        // Single compact top bar: Brand + 2-segment switcher (Alerts | Kindle Settings)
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
        topBar.addView(TextView(this).apply {
            text = "PaperDesk"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, dp(12), 0)
        })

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

        bridgeTabView = buildAlertsTab()
        settingsTabView = buildNativeKindleSettingsTab()

        contentFrame.addView(bridgeTabView)
        contentFrame.addView(settingsTabView)
        shell.addView(contentFrame)

        setContentView(shell)
        updateTabStyles()
        updateSubTabStyles()
        refreshStatus()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeTab == "settings") {
                    switchTab("bridge")
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun buildAlertsTab(): ScrollView {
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
            makeButton("Open Notification Access", "#F1F5F9", "#0F172A", "#CBD5E1") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )
        root.addView(accessCard)

        // Card 2: Kindle Connection
        val connCard = makeCard()
        addCardTitle(connCard, "Kindle Connection", "Home Wi-Fi only — zero analytics, zero internet traffic.")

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
            "192.168.1.45",
            PrefsStore.getKindleIp(this),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        ipCol.addView(ipInput)

        val portCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.32f)
        }
        portCol.addView(makeLabel("Port"))
        portInput = makeInput(
            "8088",
            PrefsStore.getKindlePort(this).toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        portCol.addView(portInput)
        ipPortRow.addView(ipCol)
        ipPortRow.addView(portCol)
        connCard.addView(ipPortRow)

        connCard.addView(makeLabel("Pairing Token"))
        tokenInput = makeInput(
            "pd_...",
            PrefsStore.getToken(this),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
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
        val saveBtn = makeButton("Save", "#F1F5F9", "#0F172A", "#CBD5E1") {
            saveConnectionFieldsIfValid(showError = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val testBtn = makeButton("Test Alert", "#EFF6FF", "#0B5CAD", "#BFDBFE") {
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

        val openSettingsBtn = makeButton("Open Kindle Settings", "#0B7EE6", "#FFFFFF", heightDp = 46) {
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
        addCardTitle(syncCard, "Forwarding & Sync")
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

        // Card 4: Allowed Apps
        val appsCard = makeCard()
        addCardTitle(appsCard, "Allowed Apps")
        allowedAppsSummaryText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, 0, 0, dp(12))
        }
        appsCard.addView(allowedAppsSummaryText)
        appsCard.addView(
            makeButton("Choose Allowed Apps", "#F1F5F9", "#0F172A", "#CBD5E1") {
                openAppPickerDialog()
            }
        )
        root.addView(appsCard)

        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(root)
        }
    }

    private fun buildNativeKindleSettingsTab(): LinearLayout {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#EEF2F7"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Sync bar: status + Refresh button
        val syncBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        settingsSyncText = TextView(this).apply {
            text = "Not synced yet"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#475569"))
            ellipsize = TextUtils.TruncateAt.END
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val refreshBtn = makeButton("Sync", "#EFF6FF", "#0B5CAD", "#BFDBFE", heightDp = 32, textSizeSp = 12f) {
            fetchKindleConfig()
        }
        syncBar.addView(settingsSyncText)
        syncBar.addView(refreshBtn)
        wrapper.addView(syncBar)

        // 4-column equal-width section switcher — zero horizontal swiping on any phone
        val subBarWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(0), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val subSeg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedBox("#EEF2F7", 10f, "#D6E0EC", 1)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        listOf(
            Pair("clock", "Clock"),
            Pair("display", "Display"),
            Pair("alerts", "Alerts"),
            Pair("more", "More")
        ).forEach { (key, label) ->
            val btn = Button(this).apply {
                text = label
                isAllCaps = false
                stateListAnimator = null
                elevation = 0f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
                minHeight = dp(34)
                minimumHeight = dp(34)
                setPadding(dp(2), dp(4), dp(2), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeSubTab = key
                    updateSubTabStyles()
                    settingsScrollView.scrollTo(0, 0)
                }
            }
            subTabBtns[key] = btn
            subSeg.addView(btn)
        }
        subBarWrap.addView(subSeg)
        wrapper.addView(subBarWrap)
        wrapper.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#D6E0EC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            )
        })

        val scrollBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(28))
        }

        // Inline offline/error card
        settingsNoticeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox("#FFFBEB", 12f, "#FCD34D", 1)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        }
        settingsNoticeText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#78350F"))
        }
        settingsRetryBtn = makeButton("Retry Connection", "#B45309", "#FFFFFF", heightDp = 38, textSizeSp = 12.5f) {
            fetchKindleConfig()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
        }
        settingsNoticeCard.addView(settingsNoticeText)
        settingsNoticeCard.addView(settingsRetryBtn)
        scrollBody.addView(settingsNoticeCard)

        val clockPanel = buildClockSubTab()
        val displayPanel = buildDisplaySubTab()
        val alertsPanel = buildKindleAlertsSubTab()
        val morePanel = buildMoreSubTab()

        subTabPanels["clock"] = clockPanel
        subTabPanels["display"] = displayPanel
        subTabPanels["alerts"] = alertsPanel
        subTabPanels["more"] = morePanel

        scrollBody.addView(clockPanel)
        scrollBody.addView(displayPanel)
        scrollBody.addView(alertsPanel)
        scrollBody.addView(morePanel)

        settingsScrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(scrollBody)
        }
        wrapper.addView(settingsScrollView)
        return wrapper
    }

    private fun buildClockSubTab(): LinearLayout {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Quick Actions Card
        val quickCard = makeCard()
        addCardTitle(quickCard, "Quick Actions")
        val quickButtons = listOf(
            makeButton("Fullscreen", "#F1F5F9", "#0F172A", "#CBD5E1") { triggerQuickAction("/api/fullscreen", "Toggled fullscreen") },
            makeButton("Light / Dark", "#F1F5F9", "#0F172A", "#CBD5E1") { triggerQuickAction("/api/invert", "Toggled E-Ink contrast") },
            makeButton("Rotate", "#F1F5F9", "#0F172A", "#CBD5E1") { triggerQuickAction("/api/orientation", "Rotated screen") },
            makeButton("Next Panel", "#F1F5F9", "#0F172A", "#CBD5E1") { triggerQuickAction("/api/panel", "Switched panel") },
            makeButton("Refresh Data", "#EFF6FF", "#0B5CAD", "#BFDBFE") { triggerQuickAction("/api/refresh", "Refreshing Kindle data...") },
            makeButton("Clear Alerts", "#FEF2F2", "#B91C1C", "#FECACA") { triggerQuickAction("/api/notify/clear", "Cleared notifications") }
        )
        addButtonGrid(quickCard, 2, quickButtons)
        panel.addView(quickCard)

        // Clock Theme Card (2-col grid)
        val themeCard = makeCard()
        addCardTitle(themeCard, "Clock Theme", "Tap any style to update your Kindle right away.")
        val tButtons = clockThemes.map { (key, label) ->
            val btn = makeButton(label, "#F8FAFC", "#1E293B", "#CBD5E1", heightDp = 46, textSizeSp = 12.5f) {
                patchConfig(JSONObject().put("clock_theme", key), "Theme: $label")
            }
            themeButtons[key] = btn
            btn
        }
        addButtonGrid(themeCard, 2, tButtons)
        panel.addView(themeCard)

        // Clock Style & Options Card
        val optCard = makeCard()
        addCardTitle(optCard, "Clock Options")
        addPickerRow(optCard, "Clock Font", "clock_font", "Geometric") {
            val cur = currentConfig.optString("clock_font", "geometric")
            val labels = clockFonts.map { it.second }.toTypedArray()
            val idx = clockFonts.indexOfFirst { it.first == cur }.coerceAtLeast(0)
            showChoiceDialog("Clock Font", labels, idx) { which ->
                val chosen = clockFonts[which]
                patchConfig(JSONObject().put("clock_font", chosen.first), "Font: ${chosen.second}")
            }
        }
        addPickerRow(optCard, "Frame Style", "clock_frame_style", "Rounded") {
            val cur = currentConfig.optString("clock_frame_style", "rounded")
            val labels = frameStyles.map { it.second }.toTypedArray()
            val idx = frameStyles.indexOfFirst { it.first == cur }.coerceAtLeast(0)
            showChoiceDialog("Clock Frame Style", labels, idx) { which ->
                val chosen = frameStyles[which]
                patchConfig(JSONObject().put("clock_frame_style", chosen.first), "Frame: ${chosen.second}")
            }
        }
        addSwitchRow(optCard, "24-hour time format", false, configKey = "use_24h") {
            patchConfig(JSONObject().put("use_24h", it))
        }
        addSwitchRow(optCard, "Show world clock strip", false, configKey = "show_world_clock") {
            patchConfig(JSONObject().put("show_world_clock", it))
        }
        addSwitchRow(optCard, "Fullscreen clock mode", false, configKey = "clock_fullscreen") {
            patchConfig(JSONObject().put("clock_fullscreen", it))
        }
        addSwitchRow(optCard, "Show info in fullscreen", true, configKey = "show_fullscreen_telemetry") {
            patchConfig(JSONObject().put("show_fullscreen_telemetry", it))
        }
        addSwitchRow(optCard, "Gallery mode", false, configKey = "gallery_mode") {
            patchConfig(JSONObject().put("gallery_mode", it))
        }
        addSwitchRow(optCard, "Photo frame mode", false, configKey = "photo_frame_mode") {
            patchConfig(JSONObject().put("photo_frame_mode", it))
        }
        addSwitchRow(optCard, "Weather-reactive art", true, isLast = true, configKey = "weather_reactive_art") {
            patchConfig(JSONObject().put("weather_reactive_art", it))
        }
        panel.addView(optCard)

        return panel
    }

    private fun buildDisplaySubTab(): LinearLayout {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }

        val screenCard = makeCard()
        addCardTitle(screenCard, "Screen & Brightness")
        screenCard.addView(makeLabel("Orientation"))
        screenCard.addView(makeSegmentedPair(
            listOf(Pair("landscape", "Landscape"), Pair("portrait", "Portrait")),
            orientationButtons
        ) { key ->
            patchConfig(JSONObject().put("orientation", key), "Orientation updated")
        })

        val flHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, dp(2))
        }
        flHead.addView(TextView(this).apply {
            text = "Frontlight Level"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        frontlightValueText = TextView(this).apply {
            text = "10 / 24"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0B5CAD"))
        }
        flHead.addView(frontlightValueText)
        screenCard.addView(flHead)

        frontlightSeek = SeekBar(this).apply {
            max = 24
            progress = 10
            setPadding(dp(4), dp(6), dp(4), dp(8))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    frontlightValueText.text = "$progress / 24"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    if (!isSyncingUi && seekBar != null) {
                        patchConfig(JSONObject().put("frontlight_level", seekBar.progress), "Brightness: ${seekBar.progress}")
                    }
                }
            })
        }
        screenCard.addView(frontlightSeek)

        val scHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(2))
        }
        scHead.addView(TextView(this).apply {
            text = "UI Scale"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        uiScaleValueText = TextView(this).apply {
            text = "100%"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0B5CAD"))
        }
        scHead.addView(uiScaleValueText)
        screenCard.addView(scHead)

        uiScaleSeek = SeekBar(this).apply {
            max = 9
            progress = 4
            setPadding(dp(4), dp(6), dp(4), dp(10))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val pct = 80 + (progress * 5)
                    uiScaleValueText.text = "$pct%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    if (!isSyncingUi && seekBar != null) {
                        val scale = (80 + (seekBar.progress * 5)) / 100.0
                        patchConfig(JSONObject().put("ui_scale", scale), "Scale: ${80 + seekBar.progress * 5}%")
                    }
                }
            })
        }
        screenCard.addView(uiScaleSeek)

        addDivider(screenCard)
        addSwitchRow(screenCard, "Dark E-Ink mode (inverted)", false, configKey = "inverted") {
            patchConfig(JSONObject().put("inverted", it))
        }
        addSwitchRow(screenCard, "Keep Kindle awake", true, configKey = "keep_awake") {
            patchConfig(JSONObject().put("keep_awake", it))
        }
        addSwitchRow(screenCard, "Auto-start on KOReader launch", false, configKey = "autostart_on_launch") {
            patchConfig(JSONObject().put("autostart_on_launch", it))
        }
        addSwitchRow(screenCard, "Show quick control bar", true, configKey = "show_quick_control_bar") {
            patchConfig(JSONObject().put("show_quick_control_bar", it))
        }
        addSwitchRow(screenCard, "Show top status strip", true, configKey = "show_status_strip") {
            patchConfig(JSONObject().put("show_status_strip", it))
        }
        addPickerRow(screenCard, "Full Screen Refresh", "full_refresh_minutes", "15 min", isLast = true) {
            val opts = listOf(1, 5, 10, 15, 30, 60)
            val labels = opts.map { "$it min" }.toTypedArray()
            val cur = currentConfig.optInt("full_refresh_minutes", 15)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Full Refresh Interval", labels, idx) { which ->
                patchConfig(JSONObject().put("full_refresh_minutes", opts[which]), "Full refresh: ${opts[which]} min")
            }
        }
        panel.addView(screenCard)

        val nightCard = makeCard()
        addCardTitle(nightCard, "Night Mode & Battery Saver")
        addSwitchRow(nightCard, "Automatic night schedule", false, configKey = "night_schedule_auto") { checked ->
            patchConfig(JSONObject().put("night_schedule_mode", if (checked) "auto" else "manual"))
        }
        addPickerRow(nightCard, "Night Start Hour", "night_start_hour", "22:00") {
            pickHour("Night Start Hour", currentConfig.optInt("night_start_hour", 22)) { h ->
                patchConfig(JSONObject().put("night_start_hour", h))
            }
        }
        addPickerRow(nightCard, "Night End Hour", "night_end_hour", "06:00") {
            pickHour("Night End Hour", currentConfig.optInt("night_end_hour", 6)) { h ->
                patchConfig(JSONObject().put("night_end_hour", h))
            }
        }
        addSwitchRow(nightCard, "Auto-invert at night", true, configKey = "auto_night_invert") {
            patchConfig(JSONObject().put("auto_night_invert", it))
        }
        addSwitchRow(nightCard, "Auto-dim frontlight at night", true, configKey = "auto_frontlight_dim") {
            patchConfig(JSONObject().put("auto_frontlight_dim", it))
        }
        addSwitchRow(nightCard, "Auto battery saver", false, configKey = "battery_saver_auto") { checked ->
            patchConfig(JSONObject().put("battery_saver_mode", if (checked) "auto" else "manual"))
        }
        addPickerRow(nightCard, "Saver Battery Threshold", "battery_saver_threshold", "20%") {
            val opts = listOf(10, 15, 20, 25, 30, 40)
            val labels = opts.map { "$it%" }.toTypedArray()
            val cur = currentConfig.optInt("battery_saver_threshold", 20)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Battery Saver Threshold", labels, idx) { which ->
                patchConfig(JSONObject().put("battery_saver_threshold", opts[which]))
            }
        }
        addSwitchRow(nightCard, "Battery saver during night", true, isLast = true, configKey = "battery_saver_at_night") {
            patchConfig(JSONObject().put("battery_saver_at_night", it))
        }
        panel.addView(nightCard)

        return panel
    }

    private fun buildKindleAlertsSubTab(): LinearLayout {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }

        // Popup Auto-Dismiss Timer (3x2 grid)
        val timerCard = makeCard()
        addCardTitle(timerCard, "Popup Auto-Dismiss Timer", "Applies to phone notifications and system reminders. Tap bottom-right on Kindle anytime to exit.")
        val timerBtns = popupTimerOptions.map { (secs, label) ->
            val btn = makeButton(label, "#F8FAFC", "#1E293B", "#CBD5E1", heightDp = 42, textSizeSp = 13f) {
                patchConfig(JSONObject().put("popup_duration_seconds", secs), "Popup timer: $label")
            }
            popupTimerButtons[secs] = btn
            btn
        }
        addButtonGrid(timerCard, 3, timerBtns, bottomGapDp = 6)
        addDivider(timerCard)
        addPickerRow(timerCard, "Inbox Expiry Time", "notifications_expire_minutes", "30 min", isLast = true) {
            val opts = listOf(10, 15, 30, 60, 120, 240)
            val labels = opts.map { "$it min" }.toTypedArray()
            val cur = currentConfig.optInt("notifications_expire_minutes", 30)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Notification Expiry", labels, idx) { which ->
                patchConfig(JSONObject().put("notifications_expire_minutes", opts[which]))
            }
        }
        panel.addView(timerCard)

        // Kindle Notifications & Popups Card
        val notifyCard = makeCard()
        addCardTitle(notifyCard, "Notifications & Popups")
        addSwitchRow(notifyCard, "Enable Kindle notifications", true, configKey = "notifications_enabled") {
            patchConfig(JSONObject().put("notifications_enabled", it))
        }
        addSwitchRow(notifyCard, "Privacy mode (hide message body)", true, configKey = "notifications_privacy_mode") {
            patchConfig(JSONObject().put("notifications_privacy_mode", it))
        }
        addSwitchRow(notifyCard, "Show pop-up banner", true, configKey = "notifications_show_banner") {
            patchConfig(JSONObject().put("notifications_show_banner", it))
        }
        addSwitchRow(notifyCard, "Do Not Disturb on Kindle", false, configKey = "notifications_dnd") {
            patchConfig(JSONObject().put("notifications_dnd", it))
        }
        addSwitchRow(notifyCard, "Block OTP & 2FA codes", true, configKey = "notifications_block_otp") {
            patchConfig(JSONObject().put("notifications_block_otp", it))
        }
        addSwitchRow(notifyCard, "Incoming call full-screen alert", true, configKey = "show_call_overlay") {
            patchConfig(JSONObject().put("show_call_overlay", it))
        }
        addSwitchRow(notifyCard, "Meeting reminder popup", true, configKey = "show_meeting_overlay") {
            patchConfig(JSONObject().put("show_meeting_overlay", it))
        }
        addSwitchRow(notifyCard, "Focus timer completion popup", true, configKey = "show_focus_popup") {
            patchConfig(JSONObject().put("show_focus_popup", it))
        }
        addSwitchRow(notifyCard, "3D printer status alerts", true, isLast = true, configKey = "show_print_alerts") {
            patchConfig(JSONObject().put("show_print_alerts", it))
        }
        panel.addView(notifyCard)

        // Phone Battery Alerts Card
        val batCard = makeCard()
        addCardTitle(batCard, "Phone Battery Alerts")
        addSwitchRow(batCard, "Show phone battery on Kindle", true, configKey = "show_phone_battery") {
            patchConfig(JSONObject().put("show_phone_battery", it))
        }
        addSwitchRow(batCard, "Full charge alert (100%)", true, configKey = "phone_battery_full_alert") {
            patchConfig(JSONObject().put("phone_battery_full_alert", it))
        }
        addSwitchRow(batCard, "Low battery alert", true, configKey = "phone_battery_low_alert") {
            patchConfig(JSONObject().put("phone_battery_low_alert", it))
        }
        addPickerRow(batCard, "Low Battery Threshold", "phone_battery_low_threshold", "15%", isLast = true) {
            val opts = listOf(5, 10, 15, 20, 25, 30, 40)
            val labels = opts.map { "$it%" }.toTypedArray()
            val cur = currentConfig.optInt("phone_battery_low_threshold", 15)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Low Battery Threshold", labels, idx) { which ->
                patchConfig(JSONObject().put("phone_battery_low_threshold", opts[which]))
            }
        }
        panel.addView(batCard)

        // Wellness Reminders Card
        val wellCard = makeCard()
        addCardTitle(wellCard, "Wellness Reminders")
        addSwitchRow(wellCard, "Enable wellness reminders", true, configKey = "wellness_reminders_enabled") {
            patchConfig(JSONObject().put("wellness_reminders_enabled", it))
        }
        addPickerRow(wellCard, "Interval", "wellness_interval_minutes", "60 min") {
            val opts = listOf(30, 45, 60, 90, 120)
            val labels = opts.map { "$it min" }.toTypedArray()
            val cur = currentConfig.optInt("wellness_interval_minutes", 60)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Reminder Interval", labels, idx) { which ->
                patchConfig(JSONObject().put("wellness_interval_minutes", opts[which]))
            }
        }
        addPickerRow(wellCard, "Start Hour", "wellness_start_hour", "09:00") {
            pickHour("Active From", currentConfig.optInt("wellness_start_hour", 9)) { h ->
                patchConfig(JSONObject().put("wellness_start_hour", h))
            }
        }
        addPickerRow(wellCard, "End Hour", "wellness_end_hour", "21:00") {
            pickHour("Active Until", currentConfig.optInt("wellness_end_hour", 21)) { h ->
                patchConfig(JSONObject().put("wellness_end_hour", h))
            }
        }
        addSwitchRow(wellCard, "Drink water reminder", true, configKey = "wellness_water_enabled") {
            patchConfig(JSONObject().put("wellness_water_enabled", it))
        }
        addSwitchRow(wellCard, "Stretch break reminder", true, configKey = "wellness_stretch_enabled") {
            patchConfig(JSONObject().put("wellness_stretch_enabled", it))
        }
        addSwitchRow(wellCard, "Posture check reminder", true, configKey = "wellness_posture_enabled") {
            patchConfig(JSONObject().put("wellness_posture_enabled", it))
        }
        addSwitchRow(wellCard, "20-20-20 eye rest reminder", false, isLast = true, configKey = "wellness_eyes_enabled") {
            patchConfig(JSONObject().put("wellness_eyes_enabled", it))
        }
        wellCard.addView(makeLabel("Custom Reminder Text"))
        wellnessTextInput = makeInput("Optional short message", "", InputType.TYPE_CLASS_TEXT)
        wellCard.addView(wellnessTextInput)
        wellCard.addView(
            makeButton("Save Custom Reminder", "#F1F5F9", "#0F172A", "#CBD5E1") {
                patchConfig(JSONObject().put("wellness_custom_text", wellnessTextInput.text.toString().trim()), "Reminder saved")
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
        )
        panel.addView(wellCard)

        return panel
    }

    private fun buildMoreSubTab(): LinearLayout {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }

        // Desk Sticky Note Card
        val noteCard = makeCard()
        addCardTitle(noteCard, "Desk Sticky Note", "Pin a quick note directly onto your Kindle dashboard.")
        noteInput = makeInput("Type a note for your desk...", "", InputType.TYPE_CLASS_TEXT)
        noteCard.addView(noteInput)
        val noteBtns = listOf(
            makeButton("Pin Note", "#0B7EE6", "#FFFFFF") {
                val txt = noteInput.text.toString().trim()
                if (txt.isNotEmpty()) {
                    postActionWithPayload("/api/note", JSONObject().put("text", txt).put("pinned", true), "Note pinned")
                }
            },
            makeButton("Clear Note", "#F1F5F9", "#0F172A", "#CBD5E1") {
                noteInput.setText("")
                postActionWithPayload("/api/note", JSONObject().put("text", "").put("pinned", false), "Note cleared")
            }
        )
        val noteRow = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        noteRow.addView(noteBtns[0].apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        })
        noteRow.addView(noteBtns[1].apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        noteCard.addView(noteRow)
        panel.addView(noteCard)

        // Weather Location Card
        val weatherCard = makeCard()
        addCardTitle(weatherCard, "Weather Location")
        weatherCard.addView(makeLabel("City Name"))
        cityInput = makeInput("e.g. Tokyo, Japan", "", InputType.TYPE_CLASS_TEXT)
        weatherCard.addView(cityInput)

        val coordRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val latCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        }
        latCol.addView(makeLabel("Latitude"))
        latInput = makeInput("35.6762", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
        latCol.addView(latInput)

        val lonCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        lonCol.addView(makeLabel("Longitude"))
        lonInput = makeInput("139.6503", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
        lonCol.addView(lonInput)
        coordRow.addView(latCol)
        coordRow.addView(lonCol)
        weatherCard.addView(coordRow)

        weatherCard.addView(makeLabel("Temperature Unit"))
        weatherCard.addView(makeSegmentedPair(
            listOf(Pair("celsius", "Celsius (°C)"), Pair("fahrenheit", "Fahrenheit (°F)")),
            tempUnitButtons
        ) { key ->
            patchConfig(JSONObject().put("temp_unit", key), "Temp unit updated")
        })

        weatherCard.addView(makeLabel("Wind Unit"))
        weatherCard.addView(makeSegmentedPair(
            listOf(Pair("kmh", "km/h"), Pair("mph", "mph")),
            windUnitButtons
        ) { key ->
            patchConfig(JSONObject().put("wind_unit", key), "Wind unit updated")
        })

        weatherCard.addView(
            makeButton("Save Location", "#0B7EE6", "#FFFFFF", heightDp = 44) {
                val obj = JSONObject()
                val city = cityInput.text.toString().trim()
                if (city.isNotEmpty()) obj.put("city_name", city)
                latInput.text.toString().trim().toDoubleOrNull()?.let { obj.put("latitude", it) }
                lonInput.text.toString().trim().toDoubleOrNull()?.let { obj.put("longitude", it) }
                if (obj.length() > 0) {
                    patchConfig(obj, "Weather location saved")
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12); bottomMargin = dp(8) }
            }
        )

        addDivider(weatherCard)
        addPickerRow(weatherCard, "Weather Refresh", "weather_refresh_minutes", "30 min") {
            val opts = listOf(15, 30, 60, 120)
            val labels = opts.map { "$it min" }.toTypedArray()
            val cur = currentConfig.optInt("weather_refresh_minutes", 30)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Weather Refresh Interval", labels, idx) { which ->
                patchConfig(JSONObject().put("weather_refresh_minutes", opts[which]))
            }
        }
        addSwitchRow(weatherCard, "Show forecast", true, configKey = "show_forecast") {
            patchConfig(JSONObject().put("show_forecast", it))
        }
        addSwitchRow(weatherCard, "Show feels-like temp", true, isLast = true, configKey = "show_feels_like") {
            patchConfig(JSONObject().put("show_feels_like", it))
        }
        panel.addView(weatherCard)

        // Visible Right Panels Card
        val panelsCard = makeCard()
        addCardTitle(panelsCard, "Dashboard Panels")
        addPickerRow(panelsCard, "Default Panel", "default_right_panel", "Weather") {
            val cur = currentConfig.optString("default_right_panel", "weather")
            val labels = panelNames.map { it.second }.toTypedArray()
            val idx = panelNames.indexOfFirst { it.first == cur }.coerceAtLeast(0)
            showChoiceDialog("Default Right Panel", labels, idx) { which ->
                val chosen = panelNames[which]
                patchConfig(JSONObject().put("default_right_panel", chosen.first), "Default: ${chosen.second}")
            }
        }
        addSwitchRow(panelsCard, "Auto-cycle panels", false, configKey = "auto_cycle_tabs") {
            patchConfig(JSONObject().put("auto_cycle_tabs", it))
        }
        addPickerRow(panelsCard, "Cycle Interval", "auto_cycle_seconds", "60s") {
            val opts = listOf(15, 30, 60, 120, 300)
            val labels = opts.map { "$it s" }.toTypedArray()
            val cur = currentConfig.optInt("auto_cycle_seconds", 60)
            val idx = opts.indexOf(cur).coerceAtLeast(0)
            showChoiceDialog("Auto-Cycle Interval", labels, idx) { which ->
                patchConfig(JSONObject().put("auto_cycle_seconds", opts[which]))
            }
        }
        val toggleKeys = listOf(
            Pair("show_calendar_tab", "Calendar panel"),
            Pair("show_smarthome_tab", "Smart Home panel"),
            Pair("show_printers_tab", "3D Printers panel"),
            Pair("show_aqi_tab", "Air Quality (AQI) panel"),
            Pair("show_tasks_tab", "Tasks panel"),
            Pair("show_focus_tab", "Focus Timer panel"),
            Pair("show_quote_tab", "Daily Quote panel"),
            Pair("show_habits_tab", "Habits panel"),
            Pair("show_media_tab", "Now Playing panel"),
            Pair("show_notifications_tab", "Notifications panel")
        )
        toggleKeys.forEachIndexed { idx, (key, label) ->
            addSwitchRow(panelsCard, label, true, isLast = (idx == toggleKeys.lastIndex), configKey = key) {
                patchConfig(JSONObject().put(key, it))
            }
        }
        panel.addView(panelsCard)

        return panel
    }

    private fun pickHour(title: String, currentHour: Int, onPicked: (Int) -> Unit) {
        val labels = Array(24) { h -> String.format("%02d:00", h) }
        showChoiceDialog(title, labels, currentHour.coerceIn(0, 23)) { which ->
            onPicked(which)
        }
    }

    private fun showFeedback(message: String, colorHex: String) {
        statusFeedbackText.text = message
        statusFeedbackText.setTextColor(Color.parseColor(colorHex))
        statusFeedbackText.visibility = View.VISIBLE
    }

    private fun showSyncStatus(message: String, colorHex: String) {
        settingsSyncText.text = message
        settingsSyncText.setTextColor(Color.parseColor(colorHex))
    }

    private fun fetchKindleConfig() {
        val ip = PrefsStore.getKindleIp(this)
        val p = PrefsStore.getKindlePort(this)
        val tok = PrefsStore.getToken(this)
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            showSyncStatus("Kindle IP not set", "#B45309")
            settingsNoticeText.text = "Enter your Kindle's private Wi-Fi IP on the Alerts tab and tap Save first."
            settingsRetryBtn.visibility = View.GONE
            settingsNoticeCard.visibility = View.VISIBLE
            return
        }
        if (PrefsStore.isWifiOnly(this) && !LanGuard.isOnWifi(this)) {
            showSyncStatus("Connect to Home Wi-Fi", "#B45309")
            settingsNoticeText.text = "Connect your phone to Home Wi-Fi to load Kindle settings."
            settingsRetryBtn.visibility = View.VISIBLE
            settingsNoticeCard.visibility = View.VISIBLE
            return
        }
        showSyncStatus("Syncing...", "#475569")
        settingsRetryBtn.visibility = View.VISIBLE
        ioExecutor.execute {
            val res = LanGuard.getJsonFromKindle(ip, p, tok, "/api/config")
            runOnUiThread {
                if (res.ok) {
                    try {
                        val obj = JSONObject(res.body)
                        currentConfig = obj
                        hasLoadedConfig = true
                        settingsNoticeCard.visibility = View.GONE
                        applyConfigToUi(obj)
                        val ver = obj.optString("plugin_version", "")
                        val suffix = if (ver.isNotEmpty()) " · v$ver" else ""
                        showSyncStatus("Connected to $ip$suffix", "#047857")
                    } catch (_: Exception) {
                        showSyncStatus("Invalid response", "#B45309")
                        settingsNoticeText.text = "Kindle returned unexpected data. Tap Retry."
                        settingsNoticeCard.visibility = View.VISIBLE
                    }
                } else {
                    showSyncStatus("Offline", "#B45309")
                    settingsNoticeText.text = res.message
                    settingsNoticeCard.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun patchConfig(patch: JSONObject, okMessage: String = "Saved to Kindle") {
        val ip = PrefsStore.getKindleIp(this)
        val p = PrefsStore.getKindlePort(this)
        val tok = PrefsStore.getToken(this)
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            showSyncStatus("Set Kindle IP in Alerts tab", "#B45309")
            return
        }
        if (PrefsStore.isWifiOnly(this) && !LanGuard.isOnWifi(this)) {
            showSyncStatus("Connect to Home Wi-Fi", "#B45309")
            return
        }
        showSyncStatus("Saving...", "#475569")
        ioExecutor.execute {
            val res = LanGuard.postConfigToKindle(ip, p, tok, "/api/config", patch)
            runOnUiThread {
                handleActionResult(res, okMessage)
            }
        }
    }

    private fun triggerQuickAction(path: String, okMessage: String) {
        postActionWithPayload(path, null, okMessage)
    }

    private fun postActionWithPayload(path: String, payload: JSONObject?, okMessage: String) {
        val ip = PrefsStore.getKindleIp(this)
        val p = PrefsStore.getKindlePort(this)
        val tok = PrefsStore.getToken(this)
        if (!LanGuard.isPrivateLanIpv4(ip)) {
            showSyncStatus("Set Kindle IP in Alerts tab", "#B45309")
            return
        }
        showSyncStatus("Applying...", "#475569")
        ioExecutor.execute {
            val res = LanGuard.postConfigToKindle(ip, p, tok, path, payload)
            runOnUiThread {
                handleActionResult(res, okMessage)
            }
        }
    }

    private fun handleActionResult(res: JsonResult, okMessage: String) {
        if (res.ok) {
            try {
                val rootObj = JSONObject(res.body)
                val cfgObj = rootObj.optJSONObject("config")
                if (cfgObj != null) {
                    currentConfig = cfgObj
                    hasLoadedConfig = true
                    applyConfigToUi(cfgObj)
                }
            } catch (_: Exception) {
            }
            settingsNoticeCard.visibility = View.GONE
            showSyncStatus(okMessage, "#047857")
        } else {
            showSyncStatus("Could not save", "#B45309")
            settingsNoticeText.text = res.message
            settingsRetryBtn.visibility = View.VISIBLE
            settingsNoticeCard.visibility = View.VISIBLE
        }
    }

    private fun applyConfigToUi(cfg: JSONObject) {
        isSyncingUi = true
        try {
            val activeTheme = cfg.optString("clock_theme", "swiss")
            themeButtons.forEach { (key, btn) ->
                styleSelectableBtn(btn, key == activeTheme)
            }
            val popupSecs = cfg.optInt("popup_duration_seconds", 10)
            popupTimerButtons.forEach { (secs, btn) ->
                styleSelectableBtn(btn, secs == popupSecs)
            }
            val orient = cfg.optString("orientation", "landscape")
            orientationButtons.forEach { (key, btn) ->
                styleSegmentBtn(btn, key == orient)
            }
            val tempUnit = cfg.optString("temp_unit", "celsius")
            tempUnitButtons.forEach { (key, btn) ->
                styleSegmentBtn(btn, key == tempUnit)
            }
            val windUnit = cfg.optString("wind_unit", "kmh")
            windUnitButtons.forEach { (key, btn) ->
                styleSegmentBtn(btn, key == windUnit)
            }

            switchBinders.forEach { (key, sw) ->
                when (key) {
                    "night_schedule_auto" -> sw.isChecked = cfg.optString("night_schedule_mode", "manual") == "auto"
                    "battery_saver_auto" -> sw.isChecked = cfg.optString("battery_saver_mode", "manual") == "auto"
                    else -> if (cfg.has(key)) sw.isChecked = cfg.optBoolean(key, sw.isChecked)
                }
            }

            val fl = cfg.optInt("frontlight_level", 10).coerceIn(0, 24)
            frontlightSeek.progress = fl
            frontlightValueText.text = "$fl / 24"

            val scPct = (cfg.optDouble("ui_scale", 1.0) * 100.0).toInt().coerceIn(80, 125)
            uiScaleSeek.progress = ((scPct - 80) / 5).coerceIn(0, 9)
            uiScaleValueText.text = "$scPct%"

            val fontKey = cfg.optString("clock_font", "geometric")
            valueBinders["clock_font"]?.text = clockFonts.firstOrNull { it.first == fontKey }?.second ?: fontKey
            val frameKey = cfg.optString("clock_frame_style", "rounded")
            valueBinders["clock_frame_style"]?.text = frameStyles.firstOrNull { it.first == frameKey }?.second ?: frameKey
            val defPanel = cfg.optString("default_right_panel", "weather")
            valueBinders["default_right_panel"]?.text = panelNames.firstOrNull { it.first == defPanel }?.second ?: defPanel

            valueBinders["full_refresh_minutes"]?.text = "${cfg.optInt("full_refresh_minutes", 15)} min"
            valueBinders["night_start_hour"]?.text = String.format("%02d:00", cfg.optInt("night_start_hour", 22))
            valueBinders["night_end_hour"]?.text = String.format("%02d:00", cfg.optInt("night_end_hour", 6))
            valueBinders["battery_saver_threshold"]?.text = "${cfg.optInt("battery_saver_threshold", 20)}%"
            valueBinders["notifications_expire_minutes"]?.text = "${cfg.optInt("notifications_expire_minutes", 30)} min"
            valueBinders["phone_battery_low_threshold"]?.text = "${cfg.optInt("phone_battery_low_threshold", 15)}%"
            valueBinders["wellness_interval_minutes"]?.text = "${cfg.optInt("wellness_interval_minutes", 60)} min"
            valueBinders["wellness_start_hour"]?.text = String.format("%02d:00", cfg.optInt("wellness_start_hour", 9))
            valueBinders["wellness_end_hour"]?.text = String.format("%02d:00", cfg.optInt("wellness_end_hour", 21))
            valueBinders["weather_refresh_minutes"]?.text = "${cfg.optInt("weather_refresh_minutes", 30)} min"
            valueBinders["auto_cycle_seconds"]?.text = "${cfg.optInt("auto_cycle_seconds", 60)}s"

            if (!noteInput.hasFocus()) noteInput.setText(cfg.optString("desk_note_text", ""))
            if (!cityInput.hasFocus()) cityInput.setText(cfg.optString("city_name", ""))
            if (!latInput.hasFocus() && cfg.has("latitude")) latInput.setText(cfg.optDouble("latitude", 0.0).toString())
            if (!lonInput.hasFocus() && cfg.has("longitude")) lonInput.setText(cfg.optDouble("longitude", 0.0).toString())
            if (!wellnessTextInput.hasFocus()) wellnessTextInput.setText(cfg.optString("wellness_custom_text", ""))
        } finally {
            isSyncingUi = false
        }
    }

    private fun styleSelectableBtn(btn: Button, active: Boolean) {
        if (active) {
            btn.background = roundedBox("#EFF6FF", 10f, "#0B7EE6", 2)
            btn.setTextColor(Color.parseColor("#0B5CAD"))
        } else {
            btn.background = roundedBox("#F8FAFC", 10f, "#CBD5E1", 1)
            btn.setTextColor(Color.parseColor("#1E293B"))
        }
    }

    private fun styleSegmentBtn(btn: Button, active: Boolean) {
        if (active) {
            btn.background = roundedBox("#0B7EE6", 8f)
            btn.setTextColor(Color.WHITE)
        } else {
            btn.background = roundedBox("#EEF2F7", 8f)
            btn.setTextColor(Color.parseColor("#475569"))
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
            if (!hasLoadedConfig) {
                fetchKindleConfig()
            }
        }
    }

    private fun updateTabStyles() {
        val bridgeActive = (activeTab == "bridge")
        tabBridgeBtn.background = roundedBox(if (bridgeActive) "#0B7EE6" else "#172033", 8f)
        tabBridgeBtn.setTextColor(Color.parseColor(if (bridgeActive) "#FFFFFF" else "#A8B8CF"))
        tabSettingsBtn.background = roundedBox(if (!bridgeActive) "#0B7EE6" else "#172033", 8f)
        tabSettingsBtn.setTextColor(Color.parseColor(if (!bridgeActive) "#FFFFFF" else "#A8B8CF"))
    }

    private fun updateSubTabStyles() {
        subTabBtns.forEach { (key, btn) ->
            val active = (key == activeSubTab)
            btn.background = roundedBox(if (active) "#0B7EE6" else "#EEF2F7", 8f)
            btn.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#475569"))
        }
        subTabPanels.forEach { (key, panel) ->
            panel.visibility = if (key == activeSubTab) View.VISIBLE else View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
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
