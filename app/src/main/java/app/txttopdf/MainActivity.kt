package app.txttopdf

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.DateFormat
import java.util.Date

enum class Screen { LANGUAGE_PICK, MAIN, SETTINGS, LOGS }

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        DebugLog.log("MainActivity created (language=${prefs.language}, restored=${savedInstanceState != null})")
        val firstScreen =
            if (BuildConfig.SHOW_LANGUAGE_PICKER_ON_FIRST_START && !prefs.languageChosen) Screen.LANGUAGE_PICK
            else Screen.MAIN
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AppRoot(firstScreen)
                }
            }
        }
    }

    /** Changes the UI language and redraws the activity in the new language. */
    fun applyLanguage(tag: String) {
        if (tag == prefs.language) return
        DebugLog.log("UI language changed: ${prefs.language} -> $tag")
        prefs.language = tag
        recreate()
    }

    /** Ends the app completely (cancels a running conversion first). */
    fun exitApp() {
        lifecycleScope.launch {
            DebugLog.log("Exit button pressed")
            if (ConversionRepository.state.value is JobState.Running) {
                ConversionService.cancel(this@MainActivity)
                withTimeoutOrNull(5_000) {
                    ConversionRepository.state.first { it !is JobState.Running }
                }
            }
            DebugLog.log("App is being closed")
            DebugLog.close()
            finishAndRemoveTask()
            delay(300)
            Process.killProcess(Process.myPid())
        }
    }

    // =====================================================================
    // Navigation
    // =====================================================================

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun AppRoot(firstScreen: Screen) {
        var screen by rememberSaveable { mutableStateOf(firstScreen) }
        val vm: MainViewModel = viewModel()
        val job by ConversionRepository.state.collectAsState()
        var showExitDialog by remember { mutableStateOf(false) }
        var menuOpen by remember { mutableStateOf(false) }

        BackHandler(enabled = screen == Screen.SETTINGS || screen == Screen.LOGS) {
            screen = if (screen == Screen.LOGS) Screen.SETTINGS else Screen.MAIN
        }

        val requestExit = {
            if (job is JobState.Running) showExitDialog = true else exitApp()
        }

        if (screen == Screen.LANGUAGE_PICK) {
            LanguagePickScreen(onContinue = {
                prefs.languageChosen = true
                DebugLog.log("First-start language confirmed: ${prefs.language}")
                screen = Screen.MAIN
            })
            return
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            when (screen) {
                                Screen.SETTINGS -> stringResource(R.string.settings)
                                Screen.LOGS -> stringResource(R.string.debug_log)
                                else -> stringResource(R.string.app_name)
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (screen != Screen.MAIN) {
                            IconButton(onClick = {
                                screen = if (screen == Screen.LOGS) Screen.SETTINGS else Screen.MAIN
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.menu))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings)) },
                                    leadingIcon = { Icon(Icons.Filled.Settings, null) },
                                    onClick = { menuOpen = false; screen = Screen.SETTINGS }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.debug_log)) },
                                    leadingIcon = { Icon(Icons.Filled.BugReport, null) },
                                    onClick = { menuOpen = false; screen = Screen.LOGS }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.exit)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) },
                                    onClick = { menuOpen = false; requestExit() }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (screen == Screen.MAIN) {
                    BottomButtons(
                        resetEnabled = job !is JobState.Running,
                        onReset = {
                            vm.resetAll()
                            Toast.makeText(this, getString(R.string.reset_done), Toast.LENGTH_SHORT).show()
                        },
                        onExit = requestExit
                    )
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (screen) {
                    Screen.MAIN -> MainScreen(vm, job)
                    Screen.SETTINGS -> SettingsScreen(onOpenLogs = { screen = Screen.LOGS })
                    Screen.LOGS -> LogsScreen()
                    Screen.LANGUAGE_PICK -> Unit
                }
            }
        }

        if (showExitDialog) {
            AlertDialog(
                onDismissRequest = { showExitDialog = false },
                title = { Text(stringResource(R.string.exit_confirm_title)) },
                text = { Text(stringResource(R.string.exit_confirm_text)) },
                confirmButton = {
                    TextButton(onClick = { showExitDialog = false; exitApp() }) {
                        Text(stringResource(R.string.exit))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExitDialog = false }) { Text(stringResource(R.string.stay)) }
                }
            )
        }
    }

    @Composable
    private fun BottomButtons(resetEnabled: Boolean, onReset: () -> Unit, onExit: () -> Unit) {
        Surface(tonalElevation = 3.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onReset, enabled = resetEnabled, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.reset), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.exit), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    // =====================================================================
    // Main screen
    // =====================================================================

    @Composable
    private fun MainScreen(vm: MainViewModel, job: JobState) {
        val context = LocalContext.current
        val running = job is JobState.Running

        val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            vm.onFilesPicked(it)
        }
        val pickSourceTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
            vm.onSourceTreePicked(it)
        }
        val pickOutputTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
            vm.onOutputTreePicked(it)
        }

        val startConversion = {
            val out = vm.effectiveOutput
            if (out != null && vm.files.isNotEmpty()) {
                ConversionService.start(context, vm.files, out)
            }
        }
        val notificationPermission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            DebugLog.log("Notification permission granted=$granted")
            startConversion()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                stringResource(R.string.subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = vm.mode == Mode.FILES,
                    onClick = { vm.changeMode(Mode.FILES) },
                    enabled = !running,
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = {}
                ) { Text(stringResource(R.string.mode_files), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                SegmentedButton(
                    selected = vm.mode == Mode.FOLDER,
                    onClick = { vm.changeMode(Mode.FOLDER) },
                    enabled = !running,
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = {}
                ) { Text(stringResource(R.string.mode_folder), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }

            when (vm.mode) {
                Mode.FILES -> Button(
                    onClick = { pickFiles.launch(arrayOf("text/plain", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !running
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_files))
                }
                Mode.FOLDER -> Button(
                    onClick = { pickSourceTree.launch(null) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !running
                ) {
                    Icon(Icons.Filled.Folder, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.pick_folder))
                }
            }

            if (vm.mode == Mode.FOLDER && vm.sourceFolderName != null) {
                InfoRow(stringResource(R.string.label_source_folder), vm.sourceFolderName!!)
            }
            if (vm.loadingFolder) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            OutlinedButton(
                onClick = { pickOutputTree.launch(null) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !running
            ) {
                Icon(Icons.Filled.Folder, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pick_output))
            }
            val outName = vm.outputFolderName
                ?: if (vm.mode == Mode.FOLDER) vm.sourceFolderName?.let { stringResource(R.string.same_folder, it) } else null
            if (outName != null) {
                InfoRow(stringResource(R.string.label_output), outName)
            } else {
                Text(
                    stringResource(
                        if (vm.mode == Mode.FOLDER) R.string.hint_output_folder_mode else R.string.hint_output_required
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (vm.noTxtFound) MessageCard(stringResource(R.string.no_txt_found))

            if (vm.files.isNotEmpty()) {
                Text(
                    stringResource(R.string.files_selected, vm.files.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        vm.files.forEach { f ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                            ) {
                                Icon(Icons.Filled.Description, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            val canConvert = vm.files.isNotEmpty() && vm.effectiveOutput != null && !running && !vm.loadingFolder
            Button(
                onClick = {
                    DebugLog.log("Convert pressed: ${vm.files.size} file(s)")
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        startConversion()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = canConvert
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.convert))
            }

            when (job) {
                is JobState.Running -> ProgressCard(job)
                is JobState.Finished -> ResultCard(job)
                JobState.Idle -> Unit
            }
        }
    }

    @Composable
    private fun ProgressCard(job: JobState.Running) {
        val context = LocalContext.current
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(job.startedAt) {
            while (true) {
                now = System.currentTimeMillis()
                delay(500)
            }
        }
        val elapsed = (now - job.startedAt).coerceAtLeast(0)
        val remaining = Eta.remainingMs(elapsed, job.fraction)
        val percent = (job.fraction * 100).toInt()

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { job.fraction },
                        modifier = Modifier.weight(1f).height(8.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.progress_percent, percent),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Text(
                    stringResource(R.string.progress_file, job.fileIndex, job.fileCount, job.fileName),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(stringResource(R.string.elapsed, TimeFormat.duration(elapsed)), style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (remaining == null) stringResource(R.string.remaining_unknown)
                    else stringResource(R.string.remaining, TimeFormat.duration(remaining)),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(onClick = { ConversionService.cancel(context) }) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }

    @Composable
    private fun ResultCard(job: JobState.Finished) {
        val text = buildString {
            append(stringResource(R.string.result_summary, job.ok, job.total))
            append("\n")
            append(stringResource(R.string.result_duration, TimeFormat.duration(job.durationMs)))
            if (job.cancelled) append("\n").append(stringResource(R.string.result_cancelled))
            if (job.timedOut) append("\n").append(stringResource(R.string.result_timeout))
            if (job.failures.isNotEmpty()) {
                append("\n\n").append(stringResource(R.string.result_errors)).append("\n")
                append(job.failures.joinToString("\n"))
            }
        }
        MessageCard(text)
    }

    @Composable
    private fun MessageCard(text: String) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text,
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }

    @Composable
    private fun InfoRow(label: String, value: String) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // =====================================================================
    // First start (GitHub edition): choose the UI language
    // =====================================================================

    @Composable
    private fun LanguagePickScreen(onContinue: () -> Unit) {
        val current = prefs.language
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp)
        ) {
            Icon(
                Icons.Filled.Translate, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.choose_language_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.choose_language_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Languages.all.forEach { lang ->
                    LanguageRow(lang, selected = lang.tag == current) { applyLanguage(lang.tag) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.continue_btn))
            }
        }
    }

    @Composable
    private fun LanguageRow(lang: AppLanguage, selected: Boolean, onSelect: () -> Unit) {
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Text(lang.nativeName, style = MaterialTheme.typography.bodyLarge)
        }
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Composable
    private fun SettingsScreen(onOpenLogs: () -> Unit) {
        val context = LocalContext.current
        var languageExpanded by rememberSaveable { mutableStateOf(false) }
        var permanent by remember { mutableStateOf(prefs.logPermanent) }
        var manual by remember { mutableStateOf(DebugLog.manualSession) }
        var minutesText by remember { mutableStateOf(prefs.logMinutesAfterStart.toString()) }
        var minutesError by remember { mutableStateOf(false) }
        var tick by remember { mutableIntStateOf(0) } // refreshes the status line

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---- Language (collapsed by default) ----
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { languageExpanded = !languageExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Translate, null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.language), fontWeight = FontWeight.SemiBold)
                        Text(
                            Languages.byTag(prefs.language).nativeName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(if (languageExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                }
                AnimatedVisibility(visible = languageExpanded) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                        Languages.all.forEach { lang ->
                            LanguageRow(lang, selected = lang.tag == prefs.language) { applyLanguage(lang.tag) }
                        }
                    }
                }
            }

            // ---- Debug log ----
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.BugReport, null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.debug_log), fontWeight = FontWeight.SemiBold)
                    }
                    key(tick, permanent, manual) { LogStatusText() }
                    Text(
                        stringResource(R.string.log_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = minutesText,
                            onValueChange = { minutesText = it.filter(Char::isDigit).take(6); minutesError = false },
                            label = { Text(stringResource(R.string.log_minutes_label)) },
                            singleLine = true,
                            isError = minutesError,
                            enabled = !permanent,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(enabled = !permanent, onClick = {
                            val v = minutesText.toIntOrNull()
                            if (v == null || v < 1 || v > LogPolicy.MAX_MINUTES) {
                                minutesError = true
                            } else {
                                prefs.logMinutesAfterStart = v
                                DebugLog.log("Log minutes after start set to $v")
                                tick++
                                Toast.makeText(context, context.getString(R.string.log_minutes_saved, v), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(stringResource(R.string.apply)) }
                    }
                    if (minutesError) {
                        Text(
                            stringResource(R.string.log_minutes_invalid),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                permanent = !permanent
                                prefs.logPermanent = permanent
                                DebugLog.log("Permanent logging set to $permanent")
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.log_permanent), modifier = Modifier.weight(1f))
                        Switch(checked = permanent, onCheckedChange = {
                            permanent = it
                            prefs.logPermanent = it
                            DebugLog.log("Permanent logging set to $it")
                        })
                    }
                    if (!manual) {
                        Button(onClick = { DebugLog.setManual(true); manual = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.log_activate_now))
                        }
                    } else {
                        OutlinedButton(onClick = { DebugLog.setManual(false); manual = false }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Stop, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.log_deactivate_now))
                        }
                    }
                    OutlinedButton(onClick = onOpenLogs, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Article, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.log_show))
                    }
                }
            }

            // ---- About ----
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.about), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.app_name))
                    Text(
                        stringResource(R.string.version, "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    @Composable
    private fun LogStatusText() {
        val policy = DebugLog.policy()
        val until = policy.activeUntil(System.currentTimeMillis())
        val text = when {
            policy.manual -> stringResource(R.string.log_status_manual)
            policy.permanent -> stringResource(R.string.log_status_permanent)
            until == null -> stringResource(R.string.log_status_inactive)
            else -> stringResource(
                R.string.log_status_until,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(until))
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (until != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // =====================================================================
    // Debug log files
    // =====================================================================

    @Composable
    private fun LogsScreen() {
        val context = LocalContext.current
        var files by remember { mutableStateOf(DebugLog.files()) }
        var selected by remember { mutableStateOf(files.firstOrNull()) }
        var pendingSave by remember { mutableStateOf<File?>(null) }

        val saveLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain")
        ) { uri ->
            val src = pendingSave
            if (uri != null && src != null) {
                val ok = runCatching {
                    DebugLog.flush()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        src.inputStream().use { it.copyTo(out) }
                    } ?: error("no stream")
                }.isSuccess
                Toast.makeText(
                    context, context.getString(if (ok) R.string.log_saved else R.string.log_save_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
            pendingSave = null
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LogStatusText()
            if (files.isEmpty()) {
                Text(stringResource(R.string.log_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                files.forEach { f ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = f == selected, onClick = { selected = f }, role = Role.RadioButton)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = f == selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${f.name} · ${android.text.format.Formatter.formatShortFileSize(context, f.length())}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                val sel = selected
                if (sel != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { shareLog(sel) }) {
                            Icon(Icons.Filled.Share, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.log_share))
                        }
                        OutlinedButton(onClick = { pendingSave = sel; saveLauncher.launch(sel.name) }) {
                            Icon(Icons.Filled.Save, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.log_save))
                        }
                    }
                    val (content, truncated) = remember(sel) { readTail(sel) }
                    if (truncated) {
                        Text(stringResource(R.string.log_truncated), style = MaterialTheme.typography.bodySmall)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            content,
                            modifier = Modifier.padding(10.dp),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        DebugLog.deleteAll()
                        files = DebugLog.files()
                        selected = files.firstOrNull()
                        Toast.makeText(context, context.getString(R.string.log_deleted), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.Delete, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.log_delete_all))
                }
            }
        }
    }

    private fun readTail(file: File, maxBytes: Int = 120_000): Pair<String, Boolean> {
        DebugLog.flush()
        return runCatching {
            val len = file.length()
            if (len <= maxBytes) file.readText() to false
            else {
                file.inputStream().use { input ->
                    input.skip(len - maxBytes)
                    String(input.readBytes(), Charsets.UTF_8) to true
                }
            }
        }.getOrDefault("" to false)
    }

    private fun shareLog(file: File) {
        DebugLog.flush()
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.log_share)))
        }.onFailure { DebugLog.log("Sharing the log failed", it) }
    }
}
