package io.github.antoniosabbatellauni.streakproof

import android.Manifest
import android.app.AlarmManager
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.google.mediapipe.tasks.decision.DecisionContext
import com.google.mediapipe.tasks.decision.DecisionMaker
import com.google.mediapipe.tasks.decision.DecisionMakerDelegate
import com.google.mediapipe.tasks.decision.DecisionMakerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

private const val TAG = "StreakProof"
private const val PHOTO_SIZE = 1024
private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

// EmbeddingGemma 2 740M, Apache-2.0. The commit in the address and the hash pin the exact file.
private const val MODEL_URL = "https://huggingface.co/litert-community/embeddinggemma-2-740m-litert-lm/resolve/" +
    "86b903a293f96d042bb92e1b7af333d94114458f/embeddinggemma-2-740m.litertlm"
private const val MODEL_SHA256 = "e7a8a2204b91e0f96e92960e84a09a89212e1633dcb7575a9bf3378b4df77f4c"

class AndroidPhone(private val activity: ComponentActivity) : Phone {
    private val photos = File(activity.filesDir, "photos").apply { mkdirs() }

    // DownloadManager can only write to external storage. This folder is private to the app too.
    private val modelFile = File(activity.getExternalFilesDir(null), "embeddinggemma-2.litertlm")
    private val partFile = File(modelFile.path + ".part")
    private val downloads = activity.getSystemService(DownloadManager::class.java)
    private val network = activity.getSystemService(ConnectivityManager::class.java)
    private val prefs = activity.getSharedPreferences("phone", 0)
    private var following: Job? = null

    override var model by mutableStateOf<Model>(if (modelFile.exists()) Model.Ready else Model.Missing)
        private set

    init {
        if (model == Model.Missing && prefs.contains("download")) follow(prefs.getLong("download", 0))
    }

    override fun downloadModel(metered: Boolean) {
        following?.cancel()
        if (prefs.contains("download")) downloads.remove(prefs.getLong("download", 0))
        partFile.delete()
        val id = downloads.enqueue(
            DownloadManager.Request(Uri.parse(MODEL_URL))
                .setTitle(activity.getString(R.string.app_name))
                .setAllowedOverMetered(metered)
                .setDestinationUri(Uri.fromFile(partFile)),
        )
        prefs.edit().putLong("download", id).putBoolean("metered", metered).apply()
        follow(id)
    }

    private fun follow(id: Long) {
        model = Model.Downloading(0f)
        val unmeteredOnly = !prefs.getBoolean("metered", false)
        following = activity.lifecycleScope.launch {
            while (true) {
                val (status, progress) = withContext(Dispatchers.IO) { query(id) }
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        model = Model.Downloading(1f)
                        // One at a time: a closed activity may still be hashing the same file.
                        val ok = installing.withLock {
                            modelFile.exists() || withContext(Dispatchers.IO + NonCancellable) {
                                sha256(partFile) == MODEL_SHA256 && partFile.renameTo(modelFile)
                            }
                        }
                        prefs.edit().remove("download").apply()
                        model = if (ok) Model.Ready else Model.Failed
                        return@launch
                    }
                    DownloadManager.STATUS_FAILED, null -> {
                        prefs.edit().remove("download").apply()
                        model = Model.Failed
                        return@launch
                    }
                    else -> model = Model.Downloading(
                        progress,
                        waiting = unmeteredOnly && status != DownloadManager.STATUS_RUNNING && network.isActiveNetworkMetered,
                    )
                }
                delay(1000)
            }
        }
    }

    private fun query(id: Long): Pair<Int?, Float> =
        downloads.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) return null to 0f
            fun long(column: String) = c.getLong(c.getColumnIndexOrThrow(column))
            val total = long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val done = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            long(DownloadManager.COLUMN_STATUS).toInt() to if (total > 0) done.toFloat() / total else 0f
        }

    private fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: IOException) {
        Log.w(TAG, "Cannot read the model", e)
        null
    }

    override suspend fun warmUp() {
        if (warm) return
        warm = true
        val blank = ByteArrayOutputStream()
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, blank)
        ask(suggested.first()) { blank.toByteArray() }
    }

    override suspend fun check(photo: String, habit: Habit): Boolean? = ask(habit) { File(photos, photo).readBytes() }

    private suspend fun ask(habit: Habit, jpeg: () -> ByteArray): Boolean? = withContext(modelThread) {
        try {
            val maker = decisionMaker ?: open().also { decisionMaker = it }
            val answer = maker.evaluateJson(DecisionContext(text = "", imageBytes = jpeg()), sceneQuestion(habit))
            val scene = JSONObject(answer).getJSONObject("results").getJSONObject("scene")
            Log.i(TAG, "${habit.kind}: ${scene.getJSONObject("probabilities")}")
            scene.getString("choice") == sceneKey(habit)
        } catch (e: Exception) {
            Log.e(TAG, "Photo check failed", e)
            null
        }
    }

    private fun open(): DecisionMaker {
        fun create(delegate: DecisionMakerDelegate) = DecisionMaker.createFromOptions(
            activity.applicationContext,
            DecisionMakerOptions.builder().setModelPath(modelFile.path).setMaxNumTokens(256).setDelegate(delegate).build(),
        )
        return try {
            create(DecisionMakerDelegate.GPU)
        } catch (e: Exception) {
            Log.w(TAG, "No GPU, using the CPU", e)
            create(DecisionMakerDelegate.CPU)
        }
    }

    private var agentWanted = false

    override val agent get() = if (AgentService.running) AgentAccess(AgentService.addresses(), AgentService.key(activity)) else null

    // Android 17 lets an app answer on the local network only with a permission.
    override fun startAgent() {
        if (Build.VERSION.SDK_INT >= 37 && activity.checkSelfPermission(LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            agentWanted = true
            activity.requestPermissions(arrayOf(LOCAL_NETWORK), 0)
        } else {
            activity.startForegroundService(Intent(activity, AgentService::class.java))
        }
    }

    /** After the permission dialog. */
    fun continueAgent() {
        if (agentWanted && activity.checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) startAgent()
        agentWanted = false
    }

    override fun stopAgent() {
        activity.stopService(Intent(activity, AgentService::class.java))
    }

    override fun resetAgentKey() {
        stopAgent()
        AgentService.forgetKey(activity)
    }

    override fun copy(secret: String) {
        val clip = ClipData.newPlainText(activity.getString(R.string.agent), secret)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    override var reminderProblem by mutableStateOf<ReminderProblem?>(null)
        private set

    fun checkReminders() {
        val problem = when {
            !activity.getSystemService(NotificationManager::class.java).areNotificationsEnabled() -> ReminderProblem.NOT_ALLOWED
            !activity.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() -> ReminderProblem.LATE
            else -> null
        }
        reminderProblem = problem?.takeUnless { prefs.getBoolean("ignore $it", false) }
    }

    override fun ignoreReminderProblem() {
        prefs.edit().putBoolean("ignore $reminderProblem", true).apply()
        checkReminders()
    }

    // Both answers are read again when the app resumes.
    override fun fixReminders() {
        val app = Uri.fromParts("package", activity.packageName, null)
        if (reminderProblem == ReminderProblem.LATE) {
            activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app))
        } else if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked notifications", false)) {
            prefs.edit().putBoolean("asked notifications", true).apply()
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        } else { // Android asks only once or twice
            activity.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName),
            )
        }
    }

    override suspend fun photo(name: String, maxSize: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            decode(File(photos, name), maxSize).asImageBitmap()
        } catch (e: IOException) {
            Log.w(TAG, "Cannot read $name", e)
            null
        }
    }

    /** Also applies the rotation stored in the file. */
    private fun decode(file: File, maxSize: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = maxSize.toFloat() / maxOf(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        }

    /** Deletes the photos no habit refers to: refused shots, days reset, habits deleted. */
    fun deleteOrphans(habits: List<Habit>) {
        val used = habits.photoNames()
        photos.listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    override fun format(date: LocalDate): String {
        val day = date.toJavaLocalDate()
        val fields = if (day.year == java.time.LocalDate.now().year) "EEEEdMMMM" else "EEEEdMMMMyyyy"
        val locale = Locale.getDefault()
        return day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, fields), locale))
            .replaceFirstChar { it.uppercase() }
    }

    @Composable
    override fun camera(modifier: Modifier): Camera {
        var granted by remember {
            mutableStateOf(activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        }
        var asked by remember { mutableStateOf(false) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
            asked = true
        }
        DisposableEffect(Unit) { // the user may come back from the settings
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    granted = activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                }
            }
            activity.lifecycle.addObserver(observer)
            onDispose { activity.lifecycle.removeObserver(observer) }
        }
        val controller = remember {
            LifecycleCameraController(activity).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
        }
        if (granted) {
            DisposableEffect(Unit) {
                controller.bindToLifecycle(activity)
                onDispose { controller.unbind() }
            }
            AndroidView(
                {
                    PreviewView(it).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE // can be clipped to a shape
                        this.controller = controller
                    }
                },
                modifier,
            )
        } else {
            LaunchedEffect(Unit) { permission.launch(Manifest.permission.CAMERA) }
            Box(modifier, Alignment.Center) {
                if (asked) {
                    Button({
                        if (activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                            permission.launch(Manifest.permission.CAMERA)
                        } else { // refused for good: only the settings can change it
                            activity.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)),
                            )
                        }
                    }) { Text(stringResource(R.string.allow_camera)) }
                }
            }
        }
        return object : Camera {
            override val ready = granted

            override suspend fun shoot(): String? {
                val raw = File.createTempFile("shot", ".jpg", activity.cacheDir)
                val taken = suspendCancellableCoroutine { result ->
                    controller.takePicture(
                        ImageCapture.OutputFileOptions.Builder(raw).build(),
                        activity.mainExecutor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                if (result.isActive) result.resume(true) else raw.delete()
                            }

                            override fun onError(e: ImageCaptureException) {
                                Log.e(TAG, "Photo not taken", e)
                                raw.delete()
                                if (result.isActive) result.resume(false)
                            }
                        },
                    )
                }
                if (!taken) return null
                return withContext(Dispatchers.IO) {
                    try {
                        val name = "${System.currentTimeMillis()}.jpg"
                        File(photos, name).outputStream().use { decode(raw, PHOTO_SIZE).compress(Bitmap.CompressFormat.JPEG, 85, it) }
                        name
                    } catch (e: IOException) {
                        Log.e(TAG, "Photo not saved", e)
                        null
                    } finally {
                        raw.delete()
                    }
                }
            }

            override fun flip() {
                val other =
                    if (controller.cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
                if (controller.hasCamera(other)) controller.cameraSelector = other
            }
        }
    }

    @Composable
    override fun backup(onRestored: (List<Habit>) -> Unit): Backup {
        val scope = rememberCoroutineScope()
        val restored by rememberUpdatedState(onRestored)
        var exporting by remember { mutableStateOf(emptyList<Habit>()) }
        fun tell(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
        val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) scope.launch {
                // Empty when Android restarted the app behind the file picker: never call that a backup.
                val ok = exporting.isNotEmpty() && withContext(Dispatchers.IO) { writeBackup(activity, uri, exporting, photos) }
                tell(if (ok) R.string.exported else R.string.not_exported)
            }
        }
        val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val habits = withContext(Dispatchers.IO) { readBackup(activity, uri, photos) }
                if (habits == null) tell(R.string.not_imported) else restored(habits)
            }
        }
        return object : Backup {
            override fun export(habits: List<Habit>) {
                exporting = habits
                create.launch("streakproof-${java.time.LocalDate.now()}.zip")
            }

            // Some file apps give a zip another type, so any file can be picked: the content is checked.
            override fun restore() = open.launch(arrayOf("*/*"))
        }
    }

    @Composable
    override fun OnBack(action: () -> Unit) = BackHandler(onBack = action)

    @Composable
    override fun EmojiPicker(onPick: (String) -> Unit) = AndroidView(
        { EmojiPickerView(it).apply { setOnEmojiPickedListener { e -> onPick(e.emoji) } } },
        Modifier.fillMaxSize(),
    )

    private companion object {
        // One model for the whole process: loading takes seconds, and it must not run twice at once.
        val modelThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        var decisionMaker: DecisionMaker? = null
        var warm = false
        val installing = Mutex()
    }
}
