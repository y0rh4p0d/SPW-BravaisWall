@file:OptIn(
    androidx.compose.runtime.InternalComposeApi::class,
    com.xuncorp.spw.workshop.api.UnstableSpwWorkshopApi::class
)

package dev.spw.bravais.host

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocal
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.currentComposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.moriafly.salt.ui.SaltTheme
import com.xuncorp.spw.workshop.api.WorkshopApi
import dev.spw.bravais.BravaisController
import dev.spw.bravais.BravaisLog
import java.lang.invoke.MethodType
import java.lang.reflect.Field
import java.lang.reflect.Method

private val WallMarkTiles = arrayOf(
    floatArrayOf(177f, 277f, 250f, 250f),
    floatArrayOf(227f, 546f, 200f, 200f),
    floatArrayOf(446f, 227f, 400f, 300f),
    floatArrayOf(446f, 546f, 250f, 250f)
)

private val WallMarkBounds = floatArrayOf(177f, 227f, 669f, 569f)

@Composable
private fun WallMark(tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(20.dp).drawBehind {
            val left = WallMarkBounds[0]
            val top = WallMarkBounds[1]
            val width = WallMarkBounds[2]
            val height = WallMarkBounds[3]
            val scale = minOf(size.width / width, size.height / height) * 0.78f
            val originX = (size.width - width * scale) / 2f
            val originY = (size.height - height * scale) / 2f
            for (tile in WallMarkTiles) {
                drawRect(
                    color = tint,
                    topLeft = Offset(
                        originX + (tile[0] - left) * scale,
                        originY + (tile[1] - top) * scale
                    ),
                    size = Size(tile[2] * scale, tile[3] * scale)
                )
            }
        }
    )
}

/** Translates discovered JVM members into Compose calls. */
class HostUiBridge(
    val targets: HostUiDiscovery.Targets,
    loader: ClassLoader,
    private val controller: BravaisController
) {
    private val targetsClassLoader = loader
    private val caption = method(targets.captionControl())
    private val page = method(targets.page().target())
    private val publicSaltTheme = targets.theme().publicSaltTheme()
    private val themeConfigs = method(targets.theme().configs())
    private val themeDark = method(targets.theme().dark())
    private val navigate = method(targets.navigate())
    private val expandPlayer = method(targets.expandPlayer())
    private val collapsePlayer = method(targets.collapsePlayer())
    private val playerState = field(targets.playerState())
    private val playerExpanded = method(targets.playerExpanded())
    private val stack = field(targets.backStack())
    private val navigatorType = stack.declaringClass
    private val locals = targets.locals().map(::field)

    var replaying = false
        private set
    private var navigator: Any? = null

    var pageHosted by mutableStateOf(false)
        private set

    fun markPageHosted() {
        if (!pageHosted) {
            pageHosted = true
            BravaisLog.info("host page hook is live")
        }
    }

    fun method(key: HostBytecodeIndex.Method): Method {
        val signature = MethodType.fromMethodDescriptorString(
            key.descriptor(), targetsClassLoader
        )
        return Class.forName(key.owner().replace('/', '.'), false, targetsClassLoader)
            .getDeclaredMethod(key.name(), *signature.parameterArray())
            .also {
                check(it.returnType == signature.returnType() && it.trySetAccessible()) {
                    "SPW UI method is inaccessible: ${key.owner()}.${key.name()}"
                }
            }
    }

    private fun field(key: HostBytecodeIndex.Field): Field =
        Class.forName(key.owner().replace('/', '.'), false, targetsClassLoader)
            .getDeclaredField(key.name())
            .also {
                check(it.type.descriptorString() == key.descriptor() && it.trySetAccessible()) {
                    "SPW UI state is inaccessible: ${key.owner()}.${key.name()}"
                }
            }

    fun capture(composer: Composer): Boolean {
        for (field in locals) {
            val local = field.get(null) as CompositionLocal<*>
            val value = runCatching { composer.consume(local) }.getOrNull()
            if (navigatorType.isInstance(value)) {
                navigator = value
                return true
            }
        }
        return false
    }

    fun enter(): Boolean {
        val host = navigator ?: return false
        val current = (stack.get(host) as? List<*>)?.lastOrNull() ?: return false
        replay {
            collapsePlayer.invoke(host)
            navigate.invoke(host, current)
        }
        return true
    }

    fun refreshPage(): Boolean = runCatching { enter() }.getOrDefault(false)

    fun replay(action: () -> Unit) {
        replaying = true
        try {
            action()
        } finally {
            replaying = false
        }
    }

    fun playerExpanded(): Boolean = navigator?.let {
        playerExpanded.invoke(playerState.get(it)) as Boolean
    } == true

    /** Opens SPW's native full-screen player / playback control sheet. */
    fun openPlayerSheet(): Boolean {
        val host = navigator ?: return false
        return runCatching {
            replay { expandPlayer.invoke(host) }
            true
        }.getOrDefault(false)
    }

    @Composable
    fun isDarkTheme(): Boolean = if (publicSaltTheme) {
        SaltThemeReader.isDarkTheme()
    } else {
        themeDark.invoke(themeConfigs.invoke(null, currentComposer)) as Boolean
    }

    @Composable
    fun HostPage() {
        page.invoke(null, currentComposer, 0)
    }

    @Composable
    fun Entry() {
        capture(currentComposer)
        recoverPage()
        val openMenu: () -> Unit = controller::open
        val icon: @Composable BoxScope.() -> Unit = {
            WallMark(
                tint = if (isDarkTheme()) Color.White else Color.Black,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        caption.invoke(
            null, openMenu, "Bravais Wall", Modifier, true, null, 0f,
            icon, currentComposer, 0, 32
        )
    }

    @Composable
    private fun recoverPage() {
        if (pageHosted) return
        LaunchedEffect(Unit) {
            repeat(3) { withFrameNanos { } }
            repeat(3) {
                if (pageHosted) return@LaunchedEffect
                if (refreshPage()) BravaisLog.info("page refresh requested after late hook install")
                repeat(4) { withFrameNanos { } }
            }
        }
        val opened = controller.active
        LaunchedEffect(opened) {
            if (!opened) return@LaunchedEffect
            repeat(3) {
                if (pageHosted) return@LaunchedEffect
                refreshPage()
                repeat(4) { withFrameNanos { } }
            }
            if (!pageHosted) {
                BravaisLog.info("page hook never ran; the player has to be restarted once")
                WorkshopApi.ui.toast(
                    "墙面未生效：此 SPW 版本需重启一次才能载入插件的界面",
                    WorkshopApi.Ui.ToastType.Warning
                )
            }
        }
    }
}

/** Isolated so legacy hosts where SaltUI is obfuscated never resolve [SaltTheme]. */
private object SaltThemeReader {
    @Composable
    fun isDarkTheme(): Boolean = SaltTheme.configs.isDarkTheme
}
