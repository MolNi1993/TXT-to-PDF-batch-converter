package app.txttopdf

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Holds the user's inputs; survives a language change (activity recreation). */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    var mode by mutableStateOf(Mode.FILES)
        private set
    var files by mutableStateOf<List<SourceFile>>(emptyList())
        private set
    var sourceTree by mutableStateOf<Uri?>(null)
        private set
    var sourceFolderName by mutableStateOf<String?>(null)
        private set
    var outputTree by mutableStateOf<Uri?>(null)
        private set
    var outputFolderName by mutableStateOf<String?>(null)
        private set
    var noTxtFound by mutableStateOf(false)
        private set
    var loadingFolder by mutableStateOf(false)
        private set

    private val resolver get() = getApplication<Application>().contentResolver

    /** Output folder actually used: chosen folder, or in folder mode the source folder. */
    val effectiveOutput: Uri? get() = outputTree ?: if (mode == Mode.FOLDER) sourceTree else null

    fun changeMode(newMode: Mode) {
        if (newMode == mode) return
        DebugLog.log("Mode changed to $newMode")
        mode = newMode
        clearSource()
    }

    fun onFilesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        files = uris.map { uri ->
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            SourceFile(uri, displayName(uri))
        }
        noTxtFound = false
        ConversionRepository.clearResult()
        DebugLog.log("Files picked: ${files.size} -> ${files.joinToString { it.name }}")
    }

    fun onSourceTreePicked(treeUri: Uri?) {
        if (treeUri == null) return
        takeTreePermission(treeUri)
        sourceTree = treeUri
        loadingFolder = true
        ConversionRepository.clearResult()
        viewModelScope.launch {
            val (name, txts) = withContext(Dispatchers.IO) {
                val tree = DocumentFile.fromTreeUri(getApplication(), treeUri)
                val list = tree?.listFiles()?.filter {
                    it.isFile && (it.name?.lowercase()?.endsWith(".txt") == true)
                }?.sortedBy { it.name?.lowercase() } ?: emptyList()
                (tree?.name ?: "?") to list.map { SourceFile(it.uri, it.name ?: "unnamed.txt") }
            }
            sourceFolderName = name
            files = txts
            noTxtFound = txts.isEmpty()
            loadingFolder = false
            DebugLog.log("Source folder picked: '$name' with ${txts.size} .txt file(s)")
        }
    }

    fun onOutputTreePicked(treeUri: Uri?) {
        if (treeUri == null) return
        takeTreePermission(treeUri)
        outputTree = treeUri
        outputFolderName = DocumentFile.fromTreeUri(getApplication(), treeUri)?.name ?: "?"
        ConversionRepository.clearResult()
        DebugLog.log("Output folder picked: '$outputFolderName'")
    }

    /** Resets all inputs and the last result. */
    fun resetAll() {
        DebugLog.log("Reset of all inputs")
        val toRelease = listOfNotNull(sourceTree, outputTree) + files.map { it.uri }
        toRelease.forEach { uri ->
            runCatching {
                resolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        mode = Mode.FILES
        clearSource()
        outputTree = null
        outputFolderName = null
        ConversionRepository.clearResult()
    }

    private fun clearSource() {
        files = emptyList()
        sourceTree = null
        sourceFolderName = null
        noTxtFound = false
        ConversionRepository.clearResult()
    }

    private fun takeTreePermission(uri: Uri) {
        runCatching {
            resolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    private fun displayName(uri: Uri): String {
        var name = "unnamed.txt"
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) name = c.getString(idx) ?: name
                }
            }
        }
        return name
    }
}
