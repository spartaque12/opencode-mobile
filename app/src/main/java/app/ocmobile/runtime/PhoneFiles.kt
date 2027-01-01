package app.ocmobile.runtime

import android.Manifest
import android.content.pm.PackageManager
import app.ocmobile.Graph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * The phone's own files (Downloads, photos, documents) inside the agent's Linux, at /sdcard, once you allow it.
 * The folder is joined when the server starts, so a permission given later takes a restart, and that waits for the
 * running replies.
 */
object PhoneFiles {
    val PERMISSIONS = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    private val storage get() = @Suppress("DEPRECATION") android.os.Environment.getExternalStorageDirectory()

    /** The server that runs now sees the files. */
    @Volatile var joined = false
        private set
    @Volatile private var waiting = false

    fun granted() = PERMISSIONS.all { Graph.app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } && storage.list() != null

    /** What proot needs to show the files, or nothing without the permission. */
    fun binds(rootfs: File): List<String> {
        if (!granted()) return emptyList()
        File(rootfs, "sdcard").mkdirs()
        // the same place by the name Android gives it: people paste that path (#70)
        File(rootfs, "storage/emulated/0").mkdirs()
        return listOf("--bind=${storage.path}:/sdcard", "--bind=${storage.path}:/storage/emulated/0")
    }

    /** Where a folder the agent sees as /sdcard/… is for the app. */
    fun host(dir: String): File? = listOf("/sdcard", "/storage/emulated/0").firstOrNull { dir == it || dir.startsWith("$it/") }
        ?.let { File(storage, dir.removePrefix(it).trimStart('/')) }

    /** Folders inside [dir] to pick from, by name. */
    fun folders(dir: String): List<String> = host(dir)?.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }?.map { it.name }
        ?.filterNot { dir == "/sdcard" && it == "Android" }?.sortedBy { it.lowercase() }.orEmpty() // i18n-ignore

    fun serverStarting() { joined = granted() }

    /** After the permission changed: the server starts again as soon as no chat is answering. */
    fun apply() {
        if (Graph.devices.isRemote || waiting || granted() == joined || Graph.runtime.state.value !is RuntimeState.Running) return
        waiting = true
        Graph.scope.launch {
            try {
                withTimeoutOrNull(600_000) { while (Graph.api.busy) delay(1_000) } ?: return@launch
                if (granted() != joined) app.ocmobile.data.BugReport.restartServer()
            } finally { waiting = false }
        }
    }
}
