package net.osmand.plus.resources

import android.system.Os
import com.mudita.map.common.di.ApplicationScope
import com.mudita.maps.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import net.osmand.PlatformUtil
import net.osmand.plus.OsmandApplication
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ResourceAutoCloser @Inject constructor(
    private val app: OsmandApplication,
    private val appFilesObserver: AppFilesObserver,
    @ApplicationScope
    private val scope: CoroutineScope
) {

    private val appResources: ResourceManager?
        get() = app.resourceManager

    fun attach() {
        appFilesObserver()
            .onEach { event ->
                when (event) {
                    is AppFilesEvent.FileRemoved ->
                        appResources?.closeFile(event.file.name)

                    is AppFilesEvent.DirsRemoved -> {
                        closeFiles(event.dirs)
                        if (BuildConfig.BUILD_TYPE != "release") dumpVoldOpened()
                    }

                    else -> Unit
                }
            }
            .launchIn(scope)
    }

    private fun closeFiles(dirs: List<File>) {
        val resources = appResources ?: return
        for ((fileName, file) in resources.getIndexFiles()) {
            if (dirs.any { file.startsWith(it) }) {
                LOG.info("Close: ${file.absoluteFile}")
                resources.closeFile(fileName)
            }
        }
    }

    private fun dumpVoldOpened() = runCatching {
        val pid = android.os.Process.myPid()
        LOG.info("[Vold dump] pid=$pid")

        fun isRemovablePath(target: String): Boolean =
            !target.startsWith("/storage/emulated/") && target.startsWith("/storage/")

        // Check open file descriptors
        runCatching {
            File("/proc/$pid/fd").listFiles()?.forEach { fd ->
                runCatching {
                    val target = Os.readlink(fd.absolutePath)
                    if (isRemovablePath(target)) {
                        LOG.info("[FD dump] Removable FD: ${fd.name} -> $target")
                    }
                }
            }
        }

        // Check memory-mapped files (vold checks /proc/PID/maps to kill)
        runCatching {
            File("/proc/$pid/maps").useLines { lines ->
                val seen = mutableSetOf<String>()
                lines.forEach { line ->
                    val path = line.substringAfterLast(" ").trim()
                    if (path.startsWith("/") && isRemovablePath(path) && seen.add(path)) {
                        LOG.info("[mmap dump] Removable mmap: $path")
                    }
                }
            }
        }
        LOG.info("[Vold dump] done")
    }

    companion object {
        private val LOG = PlatformUtil.getLog(ResourceAutoCloser::class.java)
    }
}
