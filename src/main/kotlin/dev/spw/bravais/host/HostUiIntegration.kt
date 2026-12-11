package dev.spw.bravais.host

import com.xuncorp.spw.workshop.api.WorkshopApi
import dev.spw.bravais.BravaisController
import dev.spw.bravais.BravaisLog
import java.awt.EventQueue
import java.util.concurrent.Executors

/** Resolves obfuscated SPW targets off the UI thread, then installs on the EDT. */
class HostUiIntegration(
    private val controller: BravaisController,
    private val onFailure: (Throwable) -> Unit
) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "spw-bravais-host-discovery").apply { isDaemon = true }
    }
    @Volatile
    private var closed = false
    private var hooks: HostUiHooks? = null

    fun start() {
        worker.execute {
            val startedAt = System.nanoTime()
            try {
                val host = WorkshopApi.instance.javaClass
                val index = HostBytecodeIndex.read(host)
                val main = HostUiDiscovery.discover(index)
                val discoveryMs = (System.nanoTime() - startedAt) / 1_000_000
                BravaisLog.info("host structure resolved in $discoveryMs ms")
                if (closed) return@execute
                EventQueue.invokeLater {
                    if (closed) return@invokeLater
                    try {
                        val bridge = HostUiBridge(main, host.classLoader, controller)
                        controller.onOpenNativePlayer = bridge::openPlayerSheet
                        HostUiHooks(bridge, controller).also {
                            it.install()
                            hooks = it
                        }
                        BravaisLog.info("host hooks installed; waiting for the page component")
                    } catch (failure: Throwable) {
                        BravaisLog.error("Host hook installation failed", failure)
                        if (!closed) onFailure(failure)
                    }
                }
            } catch (failure: Throwable) {
                if (!closed) {
                    BravaisLog.error("Host structural discovery failed", failure)
                    onFailure(failure)
                }
            }
        }
    }

    override fun close() {
        closed = true
        BravaisLog.info("host integration closing")
        worker.shutdownNow()
        val release = {
            controller.onOpenNativePlayer = null
            hooks?.close()
            hooks = null
        }
        if (EventQueue.isDispatchThread()) release() else EventQueue.invokeLater { release() }
    }
}
