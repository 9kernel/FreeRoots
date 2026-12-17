package org.freeroots.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.freeroots.app.R
import org.freeroots.app.data.*
import org.freeroots.app.databinding.ActivityMainBinding
import org.freeroots.app.storage.JournalDrafts
import org.freeroots.app.storage.PhotoFiles
import org.freeroots.app.storage.PortableData
import org.freeroots.core.Point
import org.maplibre.android.maps.MapView
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.time.*

class MainActivity : AppCompatActivity() {
    internal val model by viewModels<FieldModel>()
    internal val dao get() = model.dao
    internal val photoFiles by lazy { PhotoFiles(this, model.database) }
    internal val portable by lazy { PortableData(this, model.database) }
    internal val drafts by lazy { JournalDrafts(applicationContext, model.database) }
    internal var activeDraftId: String? = null
    internal var pendingDraftId: String? = null
    internal var draftCameraPath: String? = null
    internal var draftRefresh: (() -> Unit)? = null
    internal val draftImages = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val id = pendingDraftId
        pendingDraftId = null
        if (id != null && uris.isNotEmpty()) receiveDraftPhotos(id, uris)
    }
    internal val draftCamera = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val id = pendingDraftId
        val path = draftCameraPath
        pendingDraftId = null
        draftCameraPath = null
        if (path != null) {
            val file = java.io.File(path)
            if (saved && id != null) receiveDraftPhotos(id, listOf(Uri.fromFile(file))) { file.delete() }
            else file.delete()
        }
    }
    internal lateinit var binding: ActivityMainBinding
    internal val content get() = binding.content
    private val pageJobs = mutableSetOf<Job>()
    private var pageGeneration = 0
    private var backAction: (() -> Unit)? = null
    internal var currentTab = R.string.home
    internal var quickScope = JournalScope()
    private var rootGeneration = -1
    private val tabScroll = mutableMapOf<Int, Int>()
    private var positionCallback: ((Location) -> Unit)? = null
    internal var documentCallback: ((Uri) -> Unit)? = null
    internal var photosCallback: ((List<Uri>) -> Unit)? = null
    internal var cameraFile: java.io.File? = null
    internal var cameraUri: Uri? = null
    internal var activeMap: MapView? = null
    internal var selectedMapGroup: String? = null
    internal var selectedNativeMap: org.maplibre.android.offline.OfflineRegion? = null
    internal var mapViewport: Pair<Point, Double>? = null
    internal var screenCleanup: (() -> Unit)? = null

    internal val createDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val callback = documentCallback
        documentCallback = null
        if (uri != null) callback?.invoke(uri)
    }
    internal val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = documentCallback
        documentCallback = null
        if (uri != null) callback?.invoke(uri)
    }
    internal val chooseImages = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val callback = photosCallback
        photosCallback = null
        if (uris.isNotEmpty()) callback?.invoke(uris)
    }
    internal val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val callback = photosCallback
        val uri = cameraUri
        photosCallback = null
        cameraUri = null
        if (saved && uri != null && callback != null) callback(listOf(uri)) else cameraFile?.delete()
        cameraFile = null
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val callback = positionCallback
        positionCallback = null
        if (callback != null) {
            if (hasLocation()) locate(callback) else message(R.string.gps_denied)
        }
    }
    internal var microphoneCallback: (() -> Unit)? = null
    internal val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = microphoneCallback
        microphoneCallback = null
        if (granted) action?.invoke() else message(R.string.audio_denied)
    }
    internal val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, binding.root).isAppearanceLightStatusBars = !night
        WindowInsetsControllerCompat(window, binding.root).isAppearanceLightNavigationBars = !night
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(safe.left, safe.top, safe.right, maxOf(safe.bottom, ime.bottom))
            insets
        }
        binding.quickAction.setOnClickListener { quickActions(quickScope) }
        binding.brand.text = android.text.SpannableString(getString(R.string.app_name)).apply {
            if (length >= 9) setSpan(android.text.style.ForegroundColorSpan(getColor(R.color.brand_leaf)),
                4, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val previous = backAction
                if (previous != null) previous()
                else if (currentTab != R.string.home) openTab(R.string.home)
                else finish()
            }
        })
        savedInstanceState?.getBundle("tabScroll")?.let { positions ->
            for (key in positions.keySet()) key.toIntOrNull()?.let { tabScroll[it] = positions.getInt(key) }
        }
        val tab = savedInstanceState?.getInt("tab") ?: if (intent.getBooleanExtra("agenda", false)) R.string.journal else R.string.home
        val photoStations = intent.getBooleanExtra("photo_stations", false)
        pendingDraftId = savedInstanceState?.getString("pendingDraft")
        draftCameraPath = savedInstanceState?.getString("draftCamera")
        if (photoStations) photoStationsScreen() else openTab(tab)
        savedInstanceState?.getString("activeDraft")?.let { resumeJournalDraft(it) { openTab(R.string.journal) } }

    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("tab", currentTab)
        outState.putString("activeDraft", activeDraftId)
        outState.putString("pendingDraft", pendingDraftId)
        outState.putString("draftCamera", draftCameraPath)
        if (pageGeneration == rootGeneration) tabScroll[currentTab] = binding.scroll.scrollY
        outState.putBundle("tabScroll", Bundle().apply { tabScroll.forEach { (tab, y) -> putInt(tab.toString(), y) } })
        super.onSaveInstanceState(outState)
    }

    override fun onStart() { super.onStart(); activeMap?.onStart() }
    override fun onResume() { super.onResume(); activeMap?.onResume() }
    override fun onPause() { activeMap?.onPause(); super.onPause() }
    override fun onStop() { activeMap?.onStop(); super.onStop() }
    override fun onLowMemory() { super.onLowMemory(); activeMap?.onLowMemory() }
    override fun onDestroy() {
        screenCleanup?.invoke()
        activeMap?.onDestroy()
        activeMap = null
        super.onDestroy()
    }

    internal fun openTab(@StringRes tab: Int) {
        if (pageGeneration == rootGeneration) tabScroll[currentTab] = binding.scroll.scrollY
        currentTab = tab
        when (tab) {
            R.string.trees -> treeList()
            R.string.map -> mapScreen()
            R.string.journal -> journalScreen()
            R.string.more -> moreScreen()
            R.string.agenda -> { currentTab = R.string.journal; journalScreen() }
            else -> { currentTab = R.string.home; dashboard() }
        }
        rootGeneration = pageGeneration
        val y = tabScroll[currentTab] ?: 0
        binding.scroll.post { if (pageGeneration == rootGeneration) binding.scroll.scrollTo(0, y) }
    }

    internal fun page(@StringRes title: Int, previous: (() -> Unit)? = null) {
        pageGeneration++
        quickScope = JournalScope()
        activeDraftId = null
        draftRefresh = null
        binding.quickAction.visibility = View.VISIBLE
        pageJobs.toList().forEach(Job::cancel)
        pageJobs.clear()
        screenCleanup?.invoke()
        screenCleanup = null
        activeMap?.apply { onPause(); onStop(); onDestroy() }
        activeMap = null
        binding.content.removeAllViews()
        binding.primaryActions.removeAllViews()
        binding.primaryActions.visibility = View.GONE
        binding.scroll.scrollTo(0, 0)
        backAction = previous
        if (previous != null) button(R.string.back, action = previous)
        heading(getString(title))
        renderNav()
    }

    private fun renderNav() {
        val nav = binding.navigation
        nav.removeAllViews()
        listOf(
            R.string.home to R.drawable.ic_home, R.string.map to R.drawable.ic_map,
            R.string.trees to R.drawable.ic_tree, R.string.journal to R.drawable.ic_agenda,
            R.string.more to R.drawable.ic_more
        ).forEach { (label, icon) ->
            val active = label == currentTab
            val ink = getColor(if (active) R.color.accent else R.color.ink)
            val entry = TextView(this).apply {
                text = getString(label)
                textSize = 11f
                setTextColor(ink)
                isSelected = active
                isFocusable = true
                gravity = android.view.Gravity.CENTER
                minHeight = dp(56)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(dp(3), dp(7), dp(3), dp(5))
                val glyph = requireNotNull(ContextCompat.getDrawable(this@MainActivity, icon)).mutate()
                glyph.setTint(ink)
                setCompoundDrawablesRelativeWithIntrinsicBounds(null, glyph, null, null)
                compoundDrawablePadding = dp(2)
                val backgroundShape = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (active) getColor(R.color.line) else android.graphics.Color.TRANSPARENT)
                }
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x303E7550), backgroundShape, null
                )
                setOnClickListener { openTab(label) }
            }
            ViewCompat.setAccessibilityDelegate(entry, object : androidx.core.view.AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            })
            nav.addView(entry, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
        }
    }


    internal fun load(operation: suspend () -> Unit): Job {
        val job = lifecycleScope.launch {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("FreeRoots", "Screen query failed: ${error.javaClass.simpleName}")
                message(R.string.operation_failed)
            }
        }
        pageJobs.add(job)
        job.invokeOnCompletion { pageJobs.remove(job) }
        return job
    }

    internal fun act(@StringRes errorMessage: Int = R.string.operation_failed, operation: suspend () -> Unit) {
        lifecycleScope.launch {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalArgumentException) {
                message(if (errorMessage == R.string.operation_failed) R.string.invalid_input else errorMessage)
            } catch (error: Exception) {
                android.util.Log.w("FreeRoots", "Field operation failed: ${error.javaClass.simpleName}")
                message(errorMessage)
            }
        }
    }

    internal fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    internal fun message(@StringRes id: Int) = toast(getString(id))
    internal fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    internal fun paragraph(text: CharSequence, parent: LinearLayout = content, size: Float = 16f, bold: Boolean = false): TextView {
        val view = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(getColor(R.color.ink))
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(5))
        }
        parent.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return view
    }

    internal fun heading(text: String, parent: LinearLayout = content, size: Float = 32f): TextView =
        paragraph(text, parent, size, true).also { ViewCompat.setAccessibilityHeading(it, true) }

    internal fun subheading(@StringRes text: Int, parent: LinearLayout = content) = heading(getString(text), parent, 21f)

    internal fun button(@StringRes text: Int, parent: LinearLayout = content, primary: Boolean = false, action: () -> Unit) =
        button(getString(text), parent, primary, action)

    internal fun button(text: String, parent: LinearLayout = content, primary: Boolean = false, action: () -> Unit): MaterialButton {
        val style = if (primary) com.google.android.material.R.attr.materialButtonStyle else
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        return MaterialButton(this, null, style).apply {
            this.text = text
            cornerRadius = dp(14)
            minHeight = dp(48)
            setOnClickListener { action() }
            parent.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    internal fun stack(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    internal fun formDialog(@StringRes title: Int, fields: LinearLayout, @StringRes action: Int = R.string.save,
        submit: suspend () -> Boolean) {
        val scroll = ScrollView(this).apply {
            addView(fields)
            setPadding(dp(20), dp(4), dp(20), dp(4))
        }
        val dialog = MaterialAlertDialogBuilder(this).setTitle(title).setView(scroll).setNegativeButton(R.string.cancel, null)
            .setPositiveButton(action, null).create()
        dialog.show()
        val positive = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        positive.setOnClickListener {
            positive.isEnabled = false
            lifecycleScope.launch {
                try {
                    if (submit()) dialog.dismiss()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: IllegalArgumentException) {
                    message(R.string.invalid_input)
                } catch (error: java.time.DateTimeException) {
                    message(R.string.invalid_input)
                } catch (error: Exception) {
                    android.util.Log.w("FreeRoots", "Form operation failed: ${error.javaClass.simpleName}")
                    message(R.string.operation_failed)
                } finally {
                    positive.isEnabled = true
                }
            }
        }
    }

    internal fun confirm(@StringRes question: Int, @StringRes action: Int, yes: () -> Unit) {
        MaterialAlertDialogBuilder(this).setMessage(question).setNegativeButton(R.string.cancel, null)
            .setPositiveButton(action) { _, _ -> yes() }.show()
    }

    internal fun input(@StringRes label: Int, value: Any? = null, parent: LinearLayout = content,
        mode: Int = android.text.InputType.TYPE_CLASS_TEXT, labelText: String = getString(label)): EditText {
        val container = com.google.android.material.textfield.TextInputLayout(this).apply {
            hint = labelText
            setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE)
        }
        val input = com.google.android.material.textfield.TextInputEditText(container.context).apply {
            inputType = mode
            setText(value?.toString().orEmpty())
            minHeight = dp(54)
            id = View.generateViewId()
        }
        container.addView(input)
        parent.addView(container, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        return input
    }

    internal fun check(@StringRes label: Int, value: Boolean = false, parent: LinearLayout = content): CheckBox =
        CheckBox(this).apply {
            text = getString(label)
            isChecked = value
            minHeight = dp(48)
            parent.addView(this)
        }

    internal fun choices(@StringRes label: Int, labels: List<String>, index: Int = 0,
        parent: LinearLayout = content): Spinner {
        val title = paragraph(getString(label), parent)
        return Spinner(this).apply {
            id = View.generateViewId()
            title.labelFor = id
            minimumHeight = dp(48)
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
            setSelection(index.coerceIn(0, labels.lastIndex))
            parent.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
    }

    internal fun count(value: Number): String = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
        maximumFractionDigits = 2
    }.format(value)

    internal fun coordinate(value: Double): String = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
        isGroupingUsed = false
        maximumFractionDigits = 6
    }.format(value)

    internal fun dates(value: String): String = runCatching {
        LocalDate.parse(value).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(resources.configuration.locales[0]))
    }.getOrDefault(value)

    internal fun datetime(value: Long): String = java.time.format.DateTimeFormatter
        .ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
        .withLocale(resources.configuration.locales[0]).format(Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()))

    private fun hasLocation() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    internal fun locate(callback: (Location) -> Unit) {
        if (!hasLocation()) {
            positionCallback = callback
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            return
        }
        val location = getSystemService(LocationManager::class.java)
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val provider = LocationManager.GPS_PROVIDER
        if (!fine) {
            message(R.string.gps_denied)
            return
        }
        if (!location.isProviderEnabled(provider)) {
            message(R.string.gps_disabled)
            return
        }
        message(R.string.gps_wait)
        act {
            val fix = withTimeoutOrNull(20_000) { requestPosition(location, provider) }
                ?: location.getLastKnownLocation(provider)?.takeIf {
                    SystemClock.elapsedRealtime() - it.elapsedRealtimeNanos / 1_000_000 < 120_000
                }
            if (fix == null) message(R.string.gps_failed) else {
                model.lastPosition = fix
                callback(fix)
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private suspend fun requestPosition(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(this)) {
                    if (continuation.isActive) continuation.resume(it)
                }
            } else {
                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (continuation.isActive) continuation.resume(location)
                    }
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) {
                        manager.removeUpdates(this)
                        if (continuation.isActive) continuation.resume(null)
                    }
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                manager.requestLocationUpdates(provider, 0L, 0f, listener, mainLooper)
                continuation.invokeOnCancellation { manager.removeUpdates(listener) }
            }
        }
}
internal fun EditText.value(): String = text.toString().trim()
internal fun EditText.decimal(): Double? {
    val raw = value()
    if (raw.isEmpty()) return null
    if (raw.toDoubleOrNull() != null) return raw.toDouble()
    val format = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply { isGroupingUsed = false }
    val position = java.text.ParsePosition(0)
    val result = format.parse(raw, position)
    require(result != null && position.index == raw.length)
    return result.toDouble()
}
internal fun EditText.whole(): Long? = decimal()?.let { value ->
    require(value.isFinite() && value == value.toLong().toDouble())
    value.toLong()
}
internal fun Location.point() = Point(latitude, longitude)
internal const val DECIMAL = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
internal const val NOTES = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
internal val Health.label get() = when (this) {
    Health.UNKNOWN -> R.string.unknown
    Health.ALIVE -> R.string.alive
    Health.STRESSED -> R.string.stressed
    Health.DEAD -> R.string.dead
    Health.REMOVED -> R.string.removed
    Health.MISSING -> R.string.missing
}
internal val EventKind.label get() = when (this) {
    EventKind.PLANTING -> R.string.event_planting
    EventKind.WATERING -> R.string.event_watering
    EventKind.FERTILIZING -> R.string.event_fertilizing
    EventKind.PRUNING -> R.string.event_pruning
    EventKind.MEASUREMENT -> R.string.event_measurement
    EventKind.INSPECTION -> R.string.event_inspection
    EventKind.PHOTO -> R.string.event_photo
    EventKind.FLOWERING -> R.string.event_flowering
    EventKind.FRUITING -> R.string.event_fruiting
    EventKind.GERMINATION -> R.string.event_germination
    EventKind.PROTECTION -> R.string.event_protection
    EventKind.PROTECTION_REMOVAL -> R.string.event_protection_removal
    EventKind.PEST_CONTROL -> R.string.event_pest_control
    EventKind.BIODIVERSITY -> R.string.event_biodiversity
    EventKind.DAMAGE -> R.string.event_damage
    EventKind.TRANSPLANT -> R.string.event_transplant
    EventKind.RELOCATION -> R.string.event_relocation
    EventKind.REPLANTING -> R.string.event_replanting
    EventKind.DEATH -> R.string.event_death
    EventKind.REMOVAL -> R.string.event_removal
    EventKind.NOTE -> R.string.event_note
    EventKind.RAIN -> R.string.event_rain
    EventKind.CUSTOM -> R.string.event_custom
}
