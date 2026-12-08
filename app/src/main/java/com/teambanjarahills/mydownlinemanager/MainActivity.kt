package com.teambanjarahills.mydownlinemanager

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Member(val id: String, var name: String, var phone: String, var doneMonth: String = "", var memberId: String = "")

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val members = mutableListOf<Member>()
    private lateinit var main: LinearLayout
    private lateinit var listArea: LinearLayout
    private lateinit var summary: TextView
    private lateinit var search: EditText
    private var filter = "ALL"
    private var displayLimit = 100
    private val memberLimit = 3000
    private val language get() = prefs.getString("language", "en") ?: "en"
    private fun tr(en: String, te: String, hi: String = en) = when (language) { "te" -> te; "hi" -> hi; else -> en }
    private var tts: TextToSpeech? = null
    private var aiInput: EditText? = null
    private val voiceRequest = 303
    private val prefs by lazy { getSharedPreferences("downline_data", MODE_PRIVATE) }
    private val contactPermission = 201
    private val notifyPermission = 202
    private val smsPermission = 203
    private val monthKey get() = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
        if (intent?.getBooleanExtra("open_cnc_pending", false) == true) filter = "PENDING"
        tts = TextToSpeech(this, this)
        createChannel()
        askNotificationPermission()
        ReminderScheduler.scheduleNext(this)
        buildScreen()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) setTtsLanguage()
    }


    private fun checkForUpdates() {
        Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val connection = (URL("https://api.github.com/repos/Parnashr/My-Downline-Manager/releases/latest").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = JSONObject(body)
                val tag = release.optString("tag_name")
                val assets = release.optJSONArray("assets") ?: JSONArray()
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
                val latest = tag.removePrefix("v")
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
                runOnUiThread {
                    when {
                        apkUrl.isBlank() -> AlertDialog.Builder(this).setMessage("Latest release APK not found. Please try again later.").setPositiveButton("OK", null).show()
                        latest == current -> AlertDialog.Builder(this).setTitle("You're up to date").setMessage("Installed version: $current").setPositiveButton("OK", null).show()
                        else -> AlertDialog.Builder(this).setTitle("Update available")
                            .setMessage("New version: $latest\\nInstalled version: $current\\n\\nDownload the latest APK?")
                            .setPositiveButton("Download") { _, _ ->
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
                            }.setNegativeButton("Later", null).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setMessage("Could not check updates. Please check your internet connection and try again.").setPositiveButton("OK", null).show()
                }
            }
        }.start()
    }

    private fun showHomeMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "⚙️  Settings / App Language")
        popup.menu.add(0, 2, 1, "✨  Special Features")
        popup.menu.add(0, 3, 2, "📤  Backup / Share Member List")
        popup.menu.add(0, 4, 3, "🎬  CNC Reminder Center")
        popup.menu.add(0, 5, 4, "🤖  AI Assistant")
        popup.menu.add(0, 6, 5, "🔄  Check for Updates")
        popup.menu.add(0, 7, 6, "ℹ️  About App")
        popup.menu.add(0, 8, 7, "❓  Help")
        popup.menu.add(0, 9, 8, "🛍️  Vestige Product Catalogue")
        popup.menu.add(0, 10, 9, "🎟️  Product Voucher / Offers")
        popup.menu.add(0, 11, 10, "🎥  Zoom Meetings")
        popup.menu.add(0, 12, 11, "✏️  Edit Team Name")
        popup.menu.add(0, 13, 12, "🖼️  Change Team Photo")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> showLanguageSettings()
                2 -> showSpecialFeatures()
                3 -> shareBackup()
                4 -> startActivity(Intent(this, CncReminderCenterActivity::class.java))
                5 -> showAiAssistant()
                6 -> checkForUpdates()
                7 -> showAboutApp()
                8 -> showAppHelp()
                9 -> openOfficialVestigePage("https://global.myvestige.com/downloadsNew.aspx")
                10 -> showVoucherCenter()
                11 -> showZoomMeetingCenter()
                12 -> showTeamNameEditor()
                13 -> chooseTeamPhoto()
            }
            true
        }
        popup.show()
    }


    private fun chooseTeamPhoto() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, 404)
        } catch (_: Exception) {
            Toast.makeText(this, "Gallery తెరవలేకపోయాం", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showTeamNameEditor() {
        val input = EditText(this).apply {
            setSingleLine(true)
            hint = "మీ టీమ్ పేరు"
            setText(prefs.getString("team_name", "TEAM BANJARAHILLS") ?: "TEAM BANJARAHILLS")
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("✏️ Edit Team Name / టీమ్ పేరు మార్చండి")
            .setMessage("మీకు కావలసిన టీమ్ పేరును ఇక్కడ రాయండి.")
            .setView(input)
            .setPositiveButton("Save / సేవ్") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotBlank()) {
                    prefs.edit().putString("team_name", name).apply()
                    buildScreen()
                    Toast.makeText(this, "టీమ్ పేరు సేవ్ అయింది", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "టీమ్ పేరు ఖాళీగా ఉండకూడదు", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openOfficialVestigePage(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (_: Exception) {
            toast("ఈ పేజీని తెరవలేకపోయాం. ఇంటర్నెట్ కనెక్షన్ తనిఖీ చేయండి.")
        }
    }

    // Shows the official Vestige voucher/offers page inside this app.
    private fun showVoucherCenter() {
        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            webViewClient = WebViewClient()
            loadUrl("https://www.myvestige.com/offer")
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(4))
            addView(TextView(this@MainActivity).apply {
                text = "🎟️ Vestige Product Vouchers & Offers"
                textSize = 17f
                setTextColor(0xFF17365D.toInt())
                setPadding(dp(8), dp(8), dp(8), dp(12))
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            addView(webView, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Voucher Center")
            .setView(container)
            .setPositiveButton("Close", null)
            .create()
        dialog.setOnDismissListener {
            webView.stopLoading()
            webView.destroy()
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.96f).toInt(),
            (resources.displayMetrics.heightPixels * 0.84f).toInt()
        )
    }

    // Two separate daily Zoom sessions with independent links.
    private fun showZoomMeetingCenter() {
        val morningInput = EditText(this).apply {
            hint = "Morning Zoom link (https://zoom.us/...)"
            setSingleLine(true)
            textSize = 14f
            setText(prefs.getString("zoom_morning_link", ""))
        }
        val eveningInput = EditText(this).apply {
            hint = "Evening Zoom link (https://zoom.us/...)"
            setSingleLine(true)
            textSize = 14f
            setText(prefs.getString("zoom_evening_link", ""))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
            addView(TextView(this@MainActivity).apply {
                text = "🌅 Morning Zoom  •  5:00 AM – 6:00 AM"
                textSize = 16f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, dp(4), 0, dp(6))
            })
            addView(morningInput)
            addView(TextView(this@MainActivity).apply {
                text = "🌙 Evening Zoom  •  8:00 PM – 9:00 PM"
                textSize = 16f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, dp(14), 0, dp(6))
            })
            addView(eveningInput)
            addView(TextView(this@MainActivity).apply {
                text = "రెండు మీటింగ్‌లకు వేర్వేరు Zoom లింకులు నమోదు చేసి Save చేయండి."
                textSize = 12f
                setPadding(0, dp(10), 0, 0)
            })
        }
        fun validZoomLink(value: String) = value.isBlank() || (value.startsWith("https://") && value.contains("zoom.us"))
        fun saveLinks(): Boolean {
            val morning = morningInput.text.toString().trim()
            val evening = eveningInput.text.toString().trim()
            if (!validZoomLink(morning) || !validZoomLink(evening)) {
                toast("దయచేసి సరైన Zoom https:// link ఇవ్వండి")
                return false
            }
            prefs.edit()
                .putString("zoom_morning_link", morning)
                .putString("zoom_evening_link", evening)
                .apply()
            toast("రెండు Zoom లింకులు Save అయ్యాయి")
            return true
        }
        AlertDialog.Builder(this)
            .setTitle("🎥 Team Banjarahills Zoom Meetings")
            .setView(box)
            .setPositiveButton("Save Both Links") { _, _ -> saveLinks() }
            .setNeutralButton("Join Morning") { _, _ ->
                if (saveLinks()) openZoomLink(morningInput.text.toString().trim())
            }
            .setNegativeButton("Join Evening") { _, _ ->
                if (saveLinks()) openZoomLink(eveningInput.text.toString().trim())
            }
            .setOnDismissListener { }
            .show()
    }

    private fun openZoomLink(link: String) {
        if (link.isBlank()) {
            toast("ముందుగా ఆ మీటింగ్ Zoom link Save చేయండి")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (_: Exception) {
            toast("Zoom link తెరవలేకపోయాం")
        }
    }

    private fun showSpecialFeatures() {
        val options = arrayOf(
            "🔔  Monthly CNC reminder",
            "🔊  Telugu / Hindi / English voice reminder",
            "🟢  WhatsApp Boot Camp message",
            "📅  Meeting message",
            "🎬  CNC Reminder Shorts",
            "🤖  AI Assistant",
            "📞  Individual call reminder"
        )
        AlertDialog.Builder(this)
            .setTitle("Special Features / ప్రత్యేక ఫీచర్లు")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        ReminderScheduler.scheduleNext(this)
                        toast("Monthly CNC reminder scheduled")
                    }
                    1 -> speakReminder()
                    2 -> showEventMessage("BOOT CAMP")
                    3 -> showEventMessage("MEETING")
                    4 -> startActivity(Intent(this, CncReminderCenterActivity::class.java))
                    5 -> showAiAssistant()
                    6 -> AlertDialog.Builder(this)
                        .setTitle("Call Reminder")
                        .setMessage("సభ్యుడి దగ్గర ఉన్న Call Alert బటన్‌ను నొక్కి తేదీ, సమయం ఎంచుకోండి. ఆ సమయంలో నోటిఫికేషన్ వస్తుంది; దాన్ని నొక్కితే Dialer తెరుచుకుంటుంది. యాప్ స్వయంగా కాల్ చేయదు.")
                        .setPositiveButton("OK", null).show()
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun showAboutApp() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        AlertDialog.Builder(this)
            .setTitle("My Downline Manager")
            .setMessage("Team Banjarahills\\nVersion: $version\\n\\nమీ టీమ్ సభ్యులు, CNC స్థితి, రిమైండర్లు మరియు సందేశాలను నిర్వహించడానికి రూపొందించిన యాప్.")
            .setPositiveButton("OK", null).show()
    }

    private fun showAppHelp() {
        AlertDialog.Builder(this)
            .setTitle("Help / సహాయం")
            .setMessage("• Import Contacts: ఫోన్ Contacts నుంచి మీరు ఎంచుకున్న సభ్యులను జోడించండి.\\n• Add Member: సభ్యుడి వివరాలు నమోదు చేయండి.\\n• CNC Done: ఈ నెల CNC పూర్తయినట్లు గుర్తించండి.\\n• Backup: సభ్యుల జాబితాను ఫైల్/మెసేజ్‌గా భద్రపరచండి.\\n• Call Alert: రిమైండర్ సమయానికి Dialer తెరుస్తుంది; కాల్ మీరు చేయాలి.\\n• మీ సభ్యుల డేటా ఈ ఫోన్‌లోనే నిల్వ ఉంటుంది.")
            .setPositiveButton("OK", null).show()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFFF3F6FC.toInt())
            isFillViewport = true
            clipToPadding = false
            isVerticalScrollBarEnabled = true
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            minimumWidth = resources.displayMetrics.widthPixels
            setPadding(dp(16), dp(16), dp(16), dp(28))
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        scroll.addView(main)
        setContentView(scroll)

        // Clean, uncluttered home screen: essential actions only.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(12), dp(14))
            background = rounded(0xFF17365D.toInt(), 18)
        }
        val logo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(0xFFD5A642.toInt(), 14)
            val savedPhoto = prefs.getString("team_photo_uri", null)
            if (!savedPhoto.isNullOrBlank()) {
                try { setImageURI(Uri.parse(savedPhoto)) } catch (_: Exception) { setImageResource(android.R.drawable.ic_menu_gallery) }
            } else {
                setImageResource(android.R.drawable.ic_menu_gallery)
            }
            setOnClickListener { chooseTeamPhoto() }
            contentDescription = "Team photo – tap to change"
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(54), dp(54)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        brand.addView(TextView(this).apply {
            text = "My Downline Manager"
            textSize = 18f
            maxLines = 1
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        brand.addView(TextView(this).apply {
            text = prefs.getString("team_name", "TEAM BANJARAHILLS") ?: "TEAM BANJARAHILLS"
            textSize = 11f
            setTextColor(0xFFE8D7A8.toInt())
        })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val menuButton = TextView(this).apply {
            text = "⋮"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            contentDescription = "More options"
            setOnClickListener { showHomeMenu(this) }
        }
        header.addView(menuButton, LinearLayout.LayoutParams(dp(42), dp(48)))
        main.addView(header, marginParams(-1, -2, 0, 0, 0, 14))

        summary = TextView(this).apply {
            textSize = 16f
            setTextColor(0xFF17365D.toInt())
            setPadding(dp(16), dp(14), dp(16), dp(14))
            minHeight = dp(112)
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(0xFFFFFFFF.toInt(), 16)
            elevation = dp(2).toFloat()
        }
        main.addView(summary, marginParams(-1, -2, 0, 0, 0, 12))

        val quickActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        quickActions.addView(actionButton("＋  Add Member", 0xFF246BCE.toInt()) { addManual() },
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(0, 0, dp(5), 0) })
        quickActions.addView(actionButton("Import Contacts", 0xFF16856B.toInt()) { importContacts() },
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        main.addView(quickActions, marginParams(-1, -2, 0, 0, 0, 8))

        val secondActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        secondActions.addView(actionButton("CNC Reminder", 0xFF68798D.toInt()) {
            ReminderScheduler.scheduleNext(this@MainActivity)
            Toast.makeText(this@MainActivity, "Monthly CNC reminder is scheduled", Toast.LENGTH_LONG).show()
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(0, 0, dp(5), 0) })
        secondActions.addView(actionButton("Zoom Meetings", 0xFF68798D.toInt()) { showZoomMeetingCenter() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(5), 0, 0, 0) })
        main.addView(secondActions, marginParams(-1, -2, 0, 0, 0, 14))

        search = EditText(this).apply {
            hint = "🔍  ${tr("Search member name or phone", "సభ్యుడి పేరు లేదా ఫోన్ వెతకండి")}"
            setSingleLine(true)
            textSize = 15f
            setTextColor(0xFF17365D.toInt())
            setPadding(16, 8, 16, 8)
            background = rounded(0xFFFDFBFF.toInt(), 16)
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { displayLimit = 100; refreshList() }
            override fun afterTextChanged(s: Editable?) {}
        })
        main.addView(search, marginParams(-1, dp(50), 0, 0, 0, dp(8)))

        val filters = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 2, 0, 10)
        }
        listOf("ALL", "PENDING", "DONE").forEach { f ->
            val b = TextView(this).apply {
                text = f; textSize = 12f; gravity = Gravity.CENTER
                setTextColor(if (filter == f) 0xFFFFFFFF.toInt() else 0xFF23415F.toInt())
                setPadding(8, 12, 8, 12)
                background = rounded(if (filter == f) 0xFF167D9A.toInt() else 0xFFE2EAF4.toInt(), 14)
                setOnClickListener { filter = f; buildScreenRefreshFilters(); refreshList() }
            }
            filters.addView(b, LinearLayout.LayoutParams(0, dp(42), 1f).apply { setMargins(dp(3),0,dp(3),0) })
        }
        main.addView(filters)
        listArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        main.addView(listArea)
        refreshList()
    }

    private fun buildScreenRefreshFilters() {
        if (!::main.isInitialized) return
        // Rebuild the screen so the selected filter receives the active color.
        buildScreen()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun gradient(colors: IntArray, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, colors).apply { cornerRadius = dp(radius).toFloat() }

    private fun rounded(color: Int, radius: Int): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color); cornerRadius = radius.toFloat()
        }

    private fun marginParams(width: Int, height: Int, left: Int, top: Int, right: Int, bottom: Int) =
        LinearLayout.LayoutParams(width, height).apply { setMargins(left, top, right, bottom) }

    private fun weightedParams() =
        LinearLayout.LayoutParams(0, dp(62), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }

    private fun actionButton(label: String, color: Int, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label; textSize = 14f; maxLines = 2; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt()); setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(5), dp(6), dp(5), dp(6)); background = rounded(color, 14)
            setOnClickListener { action() }
        }

    private fun refreshList() {
        if (!::listArea.isInitialized) return
        val doneCount = members.count { it.doneMonth == monthKey }
        val pendingCount = members.size - doneCount
        val dashboardText = "📊  TEAM DASHBOARD\nDownline Members: ${members.size}\n🟢 CNC Done: $doneCount\n🔴 CNC Pending: $pendingCount"
        val dashboardSpannable = android.text.SpannableString(dashboardText)
        val doneStart = dashboardText.indexOf("🟢 CNC Done:")
        val pendingStart = dashboardText.indexOf("🔴 CNC Pending:")
        if (doneStart >= 0) dashboardSpannable.setSpan(android.text.style.ForegroundColorSpan(0xFF7CFF9B.toInt()), doneStart, dashboardText.length.takeIf { pendingStart < 0 } ?: pendingStart, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (pendingStart >= 0) dashboardSpannable.setSpan(android.text.style.ForegroundColorSpan(0xFFFF8A8A.toInt()), pendingStart, dashboardText.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        summary.text = dashboardSpannable
        listArea.removeAllViews()
        val q = if (::search.isInitialized) search.text.toString().trim().lowercase(Locale.getDefault()) else ""
        val filtered = members.filter {
            (it.name.lowercase(Locale.getDefault()).contains(q) || it.phone.contains(q) || it.memberId.lowercase(Locale.getDefault()).contains(q)) &&
            (filter == "ALL" || (filter == "DONE" && it.doneMonth == monthKey) || (filter == "PENDING" && it.doneMonth != monthKey))
        }
        if (filtered.isEmpty()) {
            listArea.addView(TextView(this).apply { text = tr("No members found", "సభ్యులు కనిపించలేదు"); textSize = 16f; setPadding(0,18,0,18) })
        }
        filtered.take(displayLimit).forEach { m ->
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(10,12,10,12) }
            val isCncDone = m.doneMonth == monthKey
            card.background = rounded(if (isCncDone) 0xFFE5F7E9.toInt() else 0xFFFFE8E8.toInt(), 18)
            card.addView(TextView(this).apply {
                text = "${if (isCncDone) "🟢" else "🔴"}  ${m.name}\nID: ${m.memberId.ifBlank { "—" }}\n${m.phone}\nCNC: ${if (isCncDone) "DONE" else "PENDING"}"
                textSize = 16f
                setTextColor(if (isCncDone) 0xFF176B35.toInt() else 0xFFB3261E.toInt())
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(smallButton(if (m.doneMonth == monthKey) "Undo" else "CNC Done") {
                m.doneMonth = if (m.doneMonth == monthKey) "" else monthKey
                save(); refreshList()
            })
            actions.addView(smallButton("Call") {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(m.phone)}")))
            })
            actions.addView(smallButton("WhatsApp") {
                val msg = "నమస్కారం ${m.name} గారు. Team Banjarahills నుంచి మీకు ఒక ముఖ్యమైన సమాచారం. దయచేసి Boot Camp / Meeting వివరాల కోసం స్పందించండి. ధన్యవాదాలు."
                sendWhatsApp(msg, m.phone)
            })
            actions.addView(smallButton("Call Alert") { scheduleCallReminder(m) })
            actions.addView(smallButton("Share") {
                val msg = "నమస్కారం ${m.name} గారు. Team Banjarahills నుంచి CNC రిమైండర్. ఈ నెల 2వ తేదీ నుంచి 14వ తేదీ లోపు మీ CNC పూర్తి చేసుకోండి. ధన్యవాదాలు."
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, msg)
                }, "Reminder share"))
            })
            actions.addView(smallButton("Delete") {
                AlertDialog.Builder(this).setMessage("${m.name} ను తొలగించాలా?")
                    .setPositiveButton("Delete") { _, _ -> members.remove(m); save(); refreshList() }
                    .setNegativeButton("Cancel", null).show()
            })
            card.addView(actions)
            listArea.addView(card)
            listArea.addView(View(this).apply { setBackgroundColor(0xFFCCCCCC.toInt()) }, LinearLayout.LayoutParams(-1,1))
        }
        if (filtered.size > displayLimit) {
            listArea.addView(actionButton("⬇️  Load More (${filtered.size - displayLimit} remaining)", 0xFF2878C8.toInt()) {
                displayLimit = (displayLimit + 100).coerceAtMost(memberLimit)
                refreshList()
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        }
    }

    private fun smallButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; setOnClickListener { action() }
    }

    private fun importContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), contactPermission)
        } else showContactPicker()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == contactPermission && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) showContactPicker()
        if (requestCode == notifyPermission && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) createChannel()
        if (requestCode == smsPermission && results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startBulkSmsAutomation()
    }

    private fun showContactPicker() {
        val names = mutableListOf<String>(); val phones = mutableListOf<String>(); val ids = mutableSetOf<String>()
        val c: Cursor? = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")
        c?.use {
            val ni = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val pi = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val ii = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            while (it.moveToNext()) {
                val id = it.getString(ii) ?: continue
                if (ids.add(id)) { names.add(it.getString(ni) ?: "Unknown"); phones.add(it.getString(pi) ?: "") }
            }
        }
        if (names.isEmpty()) { toast("ఫోన్‌లో Contacts కనిపించలేదు"); return }
        val selected = BooleanArray(names.size)
        val labels = names.indices.map { "${names[it]} • ${phones[it]}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("సభ్యులను ఎంపిక చేయండి")
            .setMultiChoiceItems(labels, selected) { _, which, checked -> selected[which] = checked }
            .setPositiveButton("Import Selected") { _, _ ->
                var count = 0
                names.indices.filter { selected[it] }.forEach { i ->
                    val norm = normalize(phones[i])
                    if (members.size < memberLimit && norm.isNotBlank() && members.none { normalize(it.phone) == norm }) {
                        members.add(Member(UUID.randomUUID().toString(), names[i], phones[i], memberId = "")); count++
                    }
                }
                save(); refreshList()
                toast("$count మంది సభ్యులు జోడించబడ్డారు" + if (members.size >= memberLimit) " (గరిష్ఠ పరిమితి $memberLimit)" else "")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun addManual() {
        val memberId = EditText(this).apply { hint = "ID Number / సభ్యుడి ID"; setSingleLine(true) }
        val name = EditText(this).apply { hint = "పేరు"; setSingleLine(true) }
        val phone = EditText(this).apply { hint = "ఫోన్ నంబర్"; inputType = 3; setSingleLine(true) }
        val box = LinearLayout(this).apply {
            orientation = 1; setPadding(dp(20), dp(8), dp(20), 0)
            addView(memberId); addView(name); addView(phone)
        }
        AlertDialog.Builder(this).setTitle("సభ్యుడిని జోడించండి").setView(box)
            .setPositiveButton("Save") { _, _ ->
                val idNumber = memberId.text.toString().trim()
                val n = name.text.toString().trim(); val p = phone.text.toString().trim()
                val duplicateId = idNumber.isNotBlank() && members.any { it.memberId.equals(idNumber, ignoreCase = true) }
                if (members.size >= memberLimit) { toast("గరిష్ఠంగా $memberLimit మంది సభ్యులనే జోడించవచ్చు") }
                else if (n.isNotBlank() && normalize(p).isNotBlank() && members.none { normalize(it.phone) == normalize(p) } && !duplicateId) {
                    members.add(Member(UUID.randomUUID().toString(), n, p, memberId = idNumber)); save(); refreshList()
                } else toast(if (duplicateId) "ఈ ID Number ఇప్పటికే ఉంది" else "పేరు మరియు కొత్త ఫోన్ నంబర్ ఇవ్వండి")
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showLanguageSettings() {
        val options = arrayOf("English (Default)", "తెలుగు (Telugu)", "हिन्दी (Hindi)")
        val selected = when (language) { "te" -> 1; "hi" -> 2; else -> 0 }
        AlertDialog.Builder(this).setTitle("App Language / యాప్ భాష")
            .setSingleChoiceItems(options, selected) { dialog, which ->
                val selectedLanguage = when (which) { 1 -> "te"; 2 -> "hi"; else -> "en" }
                prefs.edit().putString("language", selectedLanguage).apply()
                setTtsLanguage()
                dialog.dismiss(); buildScreen()
                toast(when (selectedLanguage) { "te" -> "తెలుగు భాష ఎంపికైంది"; "hi" -> "हिन्दी भाषा चुनी गई"; else -> "English selected" })
            }.setNegativeButton("Cancel", null).show()
    }

    private fun setTtsLanguage() {
        val locale = when (language) { "te" -> Locale("te", "IN"); "hi" -> Locale("hi", "IN"); else -> Locale("en", "IN") }
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) toast("Selected voice is not installed. Install this language in Android Text-to-Speech settings.")
    }
    private fun speak(text: String) {
        if (tts == null) { toast("Text to Speech సిద్ధంగా లేదు"); return }
        setTtsLanguage()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant_voice")
    }
    private fun speakReminder() {
        val msg = when (language) {
            "te" -> "నమస్కారం. టీమ్ బంజారాహిల్స్ నుంచి వెస్టిజ్ సి ఎన్ సి రిమైండర్. ఈ నెల రెండు నుంచి పద్నాలుగో తేదీ లోపు మీ సి ఎన్ సి పూర్తి చేసుకోండి. సహాయం కావాలంటే మీ టీమ్ లీడర్‌ను సంప్రదించండి. ధన్యవాదాలు."
            "hi" -> "नमस्ते। टीम बंजारा हिल्स की ओर से वेस्टिज सी एन सी रिमाइंडर। कृपया इस महीने की दो से चौदह तारीख के बीच अपना सी एन सी पूरा करें। सहायता के लिए अपने टीम लीडर से संपर्क करें। धन्यवाद।"
            else -> "Good morning. This is a reminder from Team Banjarahills about your Vestige CNC. Please complete your monthly CNC between the 2nd and 14th. Contact your team leader if you need help. Thank you."
        }
        speak(msg)
    }

    private fun startBulkSmsAutomation() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.SEND_SMS), smsPermission)
            return
        }
        val targets = members.filter { it.doneMonth != monthKey && it.phone.isNotBlank() }
        if (targets.isEmpty()) { toast("CNC Pending సభ్యులు లేరు"); return }
        val selected = BooleanArray(targets.size)
        val labels = targets.map { it.name + " • " + it.phone }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("SMS Automation – Pending CNC")
            .setMessage("SMS అందుకోవడానికి అంగీకరించిన సభ్యులను మాత్రమే ఎంచుకోండి. ఒక్కసారి గరిష్ఠంగా 25 SMSలు పంపబడతాయి.")
            .setMultiChoiceItems(labels, selected) { dialog, which, checked ->
                selected[which] = checked
                if (selected.count { it } > 25) {
                    selected[which] = false
                    (dialog as AlertDialog).listView.setItemChecked(which, false)
                    toast("ఒక్కసారి గరిష్ఠంగా 25 మందికే పంపవచ్చు")
                }
            }
            .setPositiveButton("Next") { _, _ ->
                val chosen = targets.filterIndexed { index, _ -> selected[index] }
                if (chosen.isEmpty()) toast("ముందుగా సభ్యులను ఎంపిక చేయండి")
                else confirmAndSendSms(chosen)
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun confirmAndSendSms(targets: List<Member>) {
        val consent = CheckBox(this).apply {
            text = "ఈ సభ్యులు SMS స్వీకరించడానికి అంగీకరించారు. SMS ఛార్జీలు వర్తించవచ్చు."
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        val preview = TextView(this).apply {
            text = "ఎంపిక చేసిన వారు: " + targets.size + "\n\nసందేశం: Team Banjarahills CNC Reminder – ఈ నెల 2 నుంచి 14 తేదీలలోపు మీ CNC పూర్తి చేయండి. SMS వద్దంటే STOP అని తెలియజేయండి."
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(preview); addView(consent) }
        AlertDialog.Builder(this).setTitle("SMS పంపడానికి నిర్ధారించండి").setView(box)
            .setPositiveButton("Send SMS") { _, _ ->
                if (!consent.isChecked) toast("సభ్యుల అనుమతి నిర్ధారించండి")
                else sendSmsBatch(targets)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun sendSmsBatch(targets: List<Member>) {
        Thread {
            var sent = 0
            var failed = 0
            val sms = getSystemService(android.telephony.SmsManager::class.java)
            for (member in targets) {
                try {
                    val message = when (language) {
                        "te" -> "నమస్కారం " + member.name + " గారు. Team Banjarahills CNC రిమైండర్: ఈ నెల 2-14 తేదీలలోపు CNC పూర్తి చేయండి. SMS వద్దంటే STOP అని చెప్పండి."
                        "hi" -> "नमस्ते " + member.name + " जी। Team Banjarahills CNC रिमाइंडर: इस महीने 2-14 तारीख के बीच CNC पूरा करें। SMS बंद करने के लिए STOP लिखें।"
                        else -> "Hello " + member.name + ", Team Banjarahills CNC reminder: Please complete CNC between 2-14 this month. Reply STOP to opt out."
                    }
                    val parts = sms.divideMessage(message)
                    if (parts.size > 1) sms.sendMultipartTextMessage(member.phone, null, parts, null, null)
                    else sms.sendTextMessage(member.phone, null, message, null, null)
                    sent++
                    Thread.sleep(2500)
                } catch (_: Exception) { failed++ }
            }
            runOnUiThread { toast("SMS పంపే అభ్యర్థనలు: " + sent + " | విఫలమైనవి: " + failed + ". SIM / SMS balance / network తనిఖీ చేయండి.") }
        }.start()
    }

    private fun scheduleCallReminder(member: Member) {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, year, month, day ->
            TimePickerDialog(this, { _, hour, minute ->
                val whenToCall = Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0); set(Calendar.MILLISECOND, 0)
                }
                if (whenToCall.timeInMillis <= System.currentTimeMillis()) {
                    toast("భవిష్యత్తు తేదీ, సమయం ఎంచుకోండి")
                } else {
                    val id = member.id.hashCode()
                    val alarmIntent = Intent(this, CallReminderReceiver::class.java).apply {
                        putExtra("member_name", member.name)
                        putExtra("member_phone", member.phone)
                        putExtra("reminder_id", id)
                    }
                    val pending = PendingIntent.getBroadcast(this, id, alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, whenToCall.timeInMillis, pending)
                    toast(member.name + " కోసం Call Alert సెట్ అయింది")
                }
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun showAiAssistant() {
        val input = EditText(this).apply {
            hint = tr("Ask about team, CNC, reminders or messages", "టీమ్, CNC, రిమైండర్లు లేదా మెసేజ్‌ల గురించి అడగండి", "टीम, CNC, रिमाइंडर या संदेश के बारे में पूछें")
            minLines = 2; textSize = 16f
        }
        aiInput = input
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(TextView(this@MainActivity).apply { text = tr("Hello! I can help with your team follow-ups.", "నమస్కారం! మీ టీమ్ ఫాలో-అప్స్‌లో సహాయం చేస్తాను.", "नमस्ते! मैं आपकी टीम फॉलो-अप में मदद कर सकता हूँ।"); textSize = 14f })
            addView(input)
            addView(actionButton("🎙️ Speak / మాట్లాడండి / बोलें", 0xFF168C82.toInt()) { startAiVoiceInput() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        }
        AlertDialog.Builder(this).setTitle("🤖 AI Assistant").setView(box)
            .setPositiveButton(tr("Ask", "అడగండి", "पूछें")) { _, _ -> answerAi(input.text.toString()) }
            .setNeutralButton(tr("Speak answer", "సమాధానం వినండి", "जवाब सुनें")) { _, _ -> answerAi(input.text.toString(), true) }
            .setNegativeButton(tr("Close", "మూసివేయండి", "बंद करें"), null).show()
    }
    private fun startAiVoiceInput() {
        try {
            val locale = when (language) { "te" -> "te-IN"; "hi" -> "hi-IN"; else -> "en-IN" }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Speak your question", "మీ ప్రశ్న చెప్పండి", "अपना सवाल बोलें"))
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) { toast("Voice input service is not available on this phone") }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 404 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                prefs.edit().putString("team_photo_uri", uri.toString()).apply()
                buildScreen()
                Toast.makeText(this, "టీమ్ ఫోటో సేవ్ అయింది", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "ఈ ఫోటోను సేవ్ చేయలేకపోయాం. మరో ఫోటో ఎంచుకోండి.", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == voiceRequest && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            aiInput?.setText(spoken)
            if (spoken.isNotBlank()) answerAi(spoken, true)
        }
    }
    private fun answerAi(question: String, speakAnswer: Boolean = false) {
        val q = question.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) { toast(tr("Please type or speak a question", "దయచేసి ప్రశ్న టైప్ చేయండి లేదా మాట్లాడండి", "कृपया सवाल लिखें या बोलें")); return }
        val total = members.size
        val done = members.count { it.doneMonth == monthKey }
        val pending = total - done
        val answer = when {
            listOf("pending", "పెండింగ్", "बाकी", "बकाया").any { q.contains(it) } ->
                when (language) { "te" -> "ఈ నెల మొత్తం $total మంది సభ్యుల్లో $pending మంది CNC పెండింగ్‌లో ఉన్నారు. $done మంది పూర్తి చేశారు."; "hi" -> "इस महीने कुल $total सदस्यों में से $pending सदस्यों का CNC बाकी है। $done सदस्यों ने पूरा किया है।"; else -> "This month, $pending of $total members have pending CNC. $done members have completed it." }
            listOf("done", "completed", "పూర్తి", "पूरा", "हो गया").any { q.contains(it) } ->
                when (language) { "te" -> "ఈ నెల $done మంది సభ్యులు CNC పూర్తి చేశారు."; "hi" -> "इस महीने $done सदस्यों ने CNC पूरा किया है।"; else -> "$done members have completed CNC this month." }
            listOf("total", "members", "మొత్తం", "సభ్యులు", "कुल", "सदस्य").any { q.contains(it) } ->
                when (language) { "te" -> "మీ యాప్‌లో మొత్తం $total మంది సభ్యులు ఉన్నారు."; "hi" -> "आपके ऐप में कुल $total टीम सदस्य हैं।"; else -> "You have $total team members in the app." }
            listOf("reminder", "రిమైండర్", "याद", "रिमाइंडर", "cnc").any { q.contains(it) } ->
                when (language) { "te" -> "ప్రతి నెల 2వ తేదీ నుంచి 14వ తేదీ మధ్య CNC పూర్తి చేయమని సభ్యులకు గుర్తు చేయండి. CNC Reminder బటన్ ఉపయోగించండి."; "hi" -> "सदस्यों को हर महीने 2 से 14 तारीख के बीच CNC पूरा करने की याद दिलाएँ। CNC Reminder बटन दबाएँ।"; else -> "Remind members to complete CNC between the 2nd and 14th each month. Use the CNC Reminder button." }
            listOf("message", "మెసేజ్", "సందేశం", "संदेश", "whatsapp", "व्हाट्सएप").any { q.contains(it) } ->
                when (language) { "te" -> "WhatsApp Boot Camp లేదా Meeting Message బటన్ ద్వారా ఆహ్వాన సందేశం తయారు చేసి షేర్ చేయవచ్చు."; "hi" -> "WhatsApp Boot Camp या Meeting Message बटन से निमंत्रण संदेश बनाकर साझा कर सकते हैं।"; else -> "Use WhatsApp Boot Camp or Meeting Message to create and share an invitation." }
            else -> when (language) { "te" -> "నేను సభ్యుల సంఖ్య, CNC Pending, CNC Completed, Reminder మరియు WhatsApp మెసేజ్‌ల గురించి సహాయం చేయగలను. ఉదా: ఈ నెల ఎంతమంది Pendingలో ఉన్నారు?"; "hi" -> "मैं सदस्य संख्या, CNC बाकी, CNC पूरा, रिमाइंडर और WhatsApp संदेशों में मदद कर सकता हूँ। उदाहरण: इस महीने कितने सदस्य बाकी हैं?"; else -> "I can help with member count, CNC pending, completed status, reminders and WhatsApp messages. Try: How many members are pending this month?" }
        }
        AlertDialog.Builder(this).setTitle("🤖 AI Assistant").setMessage(answer).setPositiveButton(tr("OK", "సరే", "ठीक है"), null).show()
        if (speakAnswer) speak(answer)
    }

    private fun showEventMessage(type: String) {
        val date = EditText(this).apply { hint = "Date (ఉదా: 30 Nov 2026)" }
        val time = EditText(this).apply { hint = "Time (ఉదా: 10:00 AM)" }
        val place = EditText(this).apply { hint = "Venue / Meeting link" }
        val details = EditText(this).apply { hint = "Extra details (optional)" }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(date); addView(time); addView(place); addView(details)
        }
        val title = if (type == "BOOT CAMP") "Boot Camp Invitation" else "Team Meeting Invitation"
        AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("Open WhatsApp") { _, _ ->
                val eventDate = date.text.toString().trim().ifBlank { "Please confirm" }
                val eventTime = time.text.toString().trim().ifBlank { "Please confirm" }
                val venue = place.text.toString().trim().ifBlank { "Will be shared soon" }
                val extra = details.text.toString().trim()
                val msg = if (type == "BOOT CAMP") {
                    "🌟 *TEAM BANJARAHILLS – BOOT CAMP* 🌟\n\nనమస్కారం Team!\nమన ప్రత్యేక Boot Camp కు మీకు ఆహ్వానం.\n📅 Date: $eventDate\n⏰ Time: $eventTime\n📍 Venue / Link: $venue\n${if (extra.isNotBlank()) "\n$extra\n" else ""}\nదయచేసి సమయానికి హాజరుకండి. మీ విజయానికి ఇది మంచి అవకాశం!\n– Team Banjarahills"
                } else {
                    "📢 *TEAM BANJARAHILLS – TEAM MEETING* 📢\n\nనమస్కారం Team!\nమన టీమ్ మీటింగ్‌కు మీ అందరికీ ఆహ్వానం.\n📅 Date: $eventDate\n⏰ Time: $eventTime\n📍 Venue / Link: $venue\n${if (extra.isNotBlank()) "\n$extra\n" else ""}\nదయచేసి తప్పకుండా సమయానికి Join అవ్వండి.\n– Team Banjarahills"
                }
                sendWhatsApp(msg)
            }.setNeutralButton("Schedule Alert") { _, _ -> chooseEventReminder(type) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun chooseEventReminder(type: String) {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, year, month, day ->
            TimePickerDialog(this, { _, hour, minute ->
                val whenToNotify = Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (whenToNotify.timeInMillis <= System.currentTimeMillis()) {
                    toast("దయచేసి భవిష్యత్తు తేదీ, సమయం ఎంచుకోండి")
                } else {
                    val eventId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
                    val alarmIntent = Intent(this, EventReminderReceiver::class.java).apply {
                        putExtra("event_type", type)
                        putExtra("event_id", eventId)
                    }
                    val pending = PendingIntent.getBroadcast(this, eventId, alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, whenToNotify.timeInMillis, pending)
                    toast("$type alert scheduled")
                }
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun sendWhatsApp(message: String, phone: String? = null) {
        val digits = phone?.filter { it.isDigit() }.orEmpty()
        val number = when {
            digits.isBlank() -> ""
            digits.length == 10 -> "91$digits"
            else -> digits
        }
        val url = "https://wa.me/$number?text=${Uri.encode(message)}"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            startActivity(Intent.createChooser(share, "Share message"))
        }
    }

    private fun shareBackup() {
        val arr = JSONArray()
        members.forEach { arr.put(JSONObject().put("id",it.id).put("memberId",it.memberId).put("name",it.name).put("phone",it.phone).put("doneMonth",it.doneMonth)) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_TEXT, arr.toString())
        }
        startActivity(Intent.createChooser(intent, "Backup share/save"))
    }

    private fun normalize(p: String) = p.filter { it.isDigit() }.takeLast(10)
    private fun save() {
        val a = JSONArray()
        members.forEach { a.put(JSONObject().put("id",it.id).put("memberId",it.memberId).put("name",it.name).put("phone",it.phone).put("done",it.doneMonth)) }
        prefs.edit().putString("members", a.toString()).apply()
    }
    private fun load() {
        try {
            val a = JSONArray(prefs.getString("members","[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                members.add(Member(o.optString("id", UUID.randomUUID().toString()),o.optString("name"),o.optString("phone"),o.optString("done"),o.optString("memberId")))
            }
        } catch (_: Exception) {}
    }
    private fun toast(s: String) = Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("cnc_reminders","CNC Reminders",NotificationManager.IMPORTANCE_HIGH))
            nm.createNotificationChannel(NotificationChannel("team_event_reminders","Boot Camp & Meeting Alerts",NotificationManager.IMPORTANCE_HIGH))
            nm.createNotificationChannel(NotificationChannel("call_reminders","Member Call Reminders",NotificationManager.IMPORTANCE_HIGH))
        }
    }
    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), notifyPermission)
    }
    override fun onDestroy() { tts?.stop(); tts?.shutdown(); super.onDestroy() }
}

object ReminderScheduler {
    fun scheduleNext(context: Context) {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (now.get(Calendar.DAY_OF_MONTH) > 14 || (now.get(Calendar.DAY_OF_MONTH) == 14 && now.after(next))) {
            next.add(Calendar.MONTH, 1); next.set(Calendar.DAY_OF_MONTH, 2)
        } else if (now.get(Calendar.DAY_OF_MONTH) < 2) next.set(Calendar.DAY_OF_MONTH, 2)
        else if (now.after(next)) next.add(Calendar.DAY_OF_MONTH, 1)
        if (next.get(Calendar.DAY_OF_MONTH) > 14) { next.add(Calendar.MONTH, 1); next.set(Calendar.DAY_OF_MONTH, 2) }
        val pi = PendingIntent.getBroadcast(context, 800, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = context.getSystemService(AlarmManager::class.java)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            val openPending = Intent(context, MainActivity::class.java).apply {
                putExtra("open_cnc_pending", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val contentIntent = PendingIntent.getActivity(
                context, 801, openPending,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context,"cnc_reminders") else Notification.Builder(context)
            notification.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Team Banjarahills – CNC Pending Follow-up")
                .setContentText("CNC Pending సభ్యుల జాబితా చూడటానికి ఇక్కడ నొక్కండి.")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
            context.getSystemService(NotificationManager::class.java).notify(800, notification.build())
        }
        ReminderScheduler.scheduleNext(context)
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) { ReminderScheduler.scheduleNext(context) }
}

 

class CallReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val name = intent?.getStringExtra("member_name") ?: "Team member"
        val phone = intent?.getStringExtra("member_phone") ?: return
        val id = intent.getIntExtra("reminder_id", phone.hashCode())
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone)))
        val dialPending = PendingIntent.getActivity(context, id, dialIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(context, "call_reminders") else Notification.Builder(context)
        notification.setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Call reminder – " + name)
            .setContentText("Tap to open the phone dialer and call " + name + ".")
            .setContentIntent(dialPending)
            .setAutoCancel(true)
        context.getSystemService(NotificationManager::class.java).notify(id, notification.build())
    }
}

class EventReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val type = intent?.getStringExtra("event_type") ?: "TEAM EVENT"
        val id = intent?.getIntExtra("event_id", 901) ?: 901
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            val notification = if (Build.VERSION.SDK_INT >= 26)
                Notification.Builder(context, "team_event_reminders") else Notification.Builder(context)
            notification.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Team Banjarahills – $type")
                .setContentText("$type starts now. Please join on time.")
                .setAutoCancel(true)
            context.getSystemService(NotificationManager::class.java).notify(id, notification.build())
        }
    }
}
