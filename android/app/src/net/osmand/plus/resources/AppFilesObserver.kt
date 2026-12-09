package net.osmand.plus.resources

import android.os.Environment
import android.os.FileObserver
import android.os.storage.StorageManager
import android.os.storage.StorageManager.StorageVolumeCallback
import android.os.storage.StorageVolume
import com.mudita.map.common.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import net.osmand.plus.OsmandApplication
import net.osmand.plus.resources.AppFilesEvent.DirsAdded
import net.osmand.plus.resources.AppFilesEvent.DirsRemoved
import net.osmand.plus.resources.AppFilesEvent.FileAdded
import net.osmand.plus.resources.AppFilesEvent.FileRemoved
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AppFilesEvent {
    data class DirsAdded(val dirs: List<File>) : AppFilesEvent
    data class DirsRemoved(val dirs: List<File>) : AppFilesEvent
    data class FileAdded(val file: File) : AppFilesEvent
    data class FileRemoved(val file: File) : AppFilesEvent
}

interface DirWatcher {
    fun startWatching()
    fun stopWatching()
}

fun interface DirWatcherFactory {
    fun create(dir: File, onAdded: (File) -> Unit, onRemoved: (File) -> Unit): DirWatcher
}

class DirWatcherImpl(
    private val dir: File,
    private val onAdded: (File) -> Unit,
    private val onRemoved: (File) -> Unit,
) : FileObserver(listOf(dir), CLOSE_WRITE or DELETE or MOVED_FROM or MOVED_TO), DirWatcher {
    override fun onEvent(event: Int, path: String?) {
        if (path == null) return
        val file = File(dir, path)
        when (event) {
            CLOSE_WRITE, MOVED_TO -> onAdded(file)
            DELETE, MOVED_FROM -> onRemoved(file)
        }
    }
}

@Singleton
class AppFilesObserver @Inject constructor(
    private val application: OsmandApplication,
    @ApplicationScope private val scope: CoroutineScope,
    private val dirWatcherFactory: DirWatcherFactory,
) {

    private val storageManager = application.getSystemService(StorageManager::class.java)

    private val changesFlows = mutableMapOf<String, SharedFlow<AppFilesEvent>>()

    operator fun invoke(subDir: String = ""): Flow<AppFilesEvent> =
        synchronized(changesFlows) {
            changesFlows.getOrPut(subDir) {
                createChangesFlow(subDir)
                    .shareIn(scope, SharingStarted.Lazily, replay = 0)
            }
        }.onStart {
            val currentDirs = currentDirsByVolumeUuid(subDir).values.flatten()
            emit(DirsAdded(currentDirs))
        }

    private fun createChangesFlow(subDir: String): Flow<AppFilesEvent> = callbackFlow {
        val watchers = mutableMapOf<File, DirWatcher>()
        val volumeDirs = mutableMapOf<String?, List<File>>()

        fun watchDir(dir: File) {
            if (!dir.exists()) return
            watchers.remove(dir)?.stopWatching()
            val watcher = dirWatcherFactory.create(
                dir = dir,
                onAdded = { trySend(FileAdded(it)) },
                onRemoved = { trySend(FileRemoved(it)) },
            )
            watchers[dir] = watcher
            watcher.startWatching()
        }

        fun unwatchDir(dir: File) {
            watchers.remove(dir)?.stopWatching()
        }

        fun onVolumeMount(volume: StorageVolume) {
            val uuid = volume.uuid ?: return
            val dirs = appDirsForVolume(volume.directory, subDir)
            if (dirs.isEmpty()) return
            volumeDirs[uuid] = dirs
            dirs.forEach { dir -> watchDir(dir) }
            trySend(DirsAdded(dirs))
        }

        fun onVolumeEject(volume: StorageVolume) {
            val uuid = volume.uuid ?: return
            val dirs = volumeDirs.remove(uuid)
            dirs?.forEach { dir -> unwatchDir(dir) }
            dirs?.let { trySend(DirsRemoved(it)) }
        }

        val currentDirs = currentDirsByVolumeUuid(subDir)
        currentDirs.forEach { (uuid, dirs) ->
            volumeDirs[uuid] = dirs
            dirs.forEach { file -> watchDir(file) }
        }

        val callback = volumeCallback(onMount = ::onVolumeMount, onEject = ::onVolumeEject)
        storageManager.registerStorageVolumeCallback(application.mainExecutor, callback)

        awaitClose {
            watchers.values.forEach { it.stopWatching() }
            watchers.clear()
            volumeDirs.clear()
            storageManager.unregisterStorageVolumeCallback(callback)
        }
    }

    private fun volumeCallback(
        onMount: (StorageVolume) -> Unit,
        onEject: (StorageVolume) -> Unit,
    ): StorageVolumeCallback = object : StorageVolumeCallback() {
        override fun onStateChanged(volume: StorageVolume) {
            if (!volume.isRemovable) return
            when (volume.state) {
                Environment.MEDIA_MOUNTED -> onMount(volume)
                Environment.MEDIA_EJECTING, Environment.MEDIA_REMOVED -> onEject(volume)
            }
        }
    }

    private fun appDirs(): List<File> =
        application.getExternalFilesDirs(null).filterNotNull()

    private fun appDirsForVolume(volumeDir: File?, subDir: String): List<File> =
        if (volumeDir != null)
            appDirs()
                .filter { it.startsWith(volumeDir) }
                .map { dir ->
                    val target = File(dir, subDir)
                    if (!target.exists()) target.mkdirs()
                    target
                }
        else emptyList()

    private fun currentDirsByVolumeUuid(subDir: String): Map<String?, List<File>> =
        storageManager.storageVolumes
            .filter { it.state == Environment.MEDIA_MOUNTED }
            .mapNotNull { volume ->
                val uuid = volume.uuid
                val dirs = appDirsForVolume(volume.directory, subDir)
                if (!dirs.isEmpty()) uuid to dirs else null
            }
            .toMap()
}
