@file:OptIn(androidx.compose.runtime.InternalComposeApi::class)

package dev.spw.bravais.host

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentComposer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.WindowPlacement
import dev.spw.bravais.BravaisController
import dev.spw.bravais.BravaisLog
import dev.spw.bravais.ui.BravaisWall
import java.awt.KeyboardFocusManager
import java.awt.Window

/** Keeps SPW's page/state in composition while Bravais Wall owns the content area (or full window). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BravaisSurface(
    bridge: HostUiBridge,
    controller: BravaisController
) {
    val active = controller.active
    val fullscreen = active && controller.fullscreen
    SideEffect { bridge.markPageHosted() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .drawWithContent { if (!active) drawContent() }
                .focusProperties { canFocus = !active }
                .pointerInput(active) {
                    if (active) awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll ||
                                event.type == PointerEventType.Move ||
                                event.type == PointerEventType.Enter ||
                                event.type == PointerEventType.Exit
                            ) {
                                continue
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .then(if (active) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            bridge.HostPage()
            bridge.capture(currentComposer)
        }
        if (active) {
            androidx.compose.runtime.LaunchedEffect(active) {
                repeat(20) {
                    if (bridge.enter()) return@LaunchedEffect
                    androidx.compose.runtime.withFrameNanos { }
                }
            }
        }
        if (active) {
            val darkTheme = bridge.isDarkTheme()
            if (fullscreen) {
                // Edge-to-edge immersive fullscreen: expand the host ComposeWindow to fullscreen
                // (restoring previous placement on exit) and host the wall in a full-window Dialog
                // layer above SPW's sidebar, titlebar, and mini-player.
                val hostWindow = findHostComposeWindow()
                DisposableEffect(hostWindow) {
                    val previous = hostWindow?.placement
                    if (hostWindow != null && previous != WindowPlacement.Fullscreen) {
                        runCatching { hostWindow.placement = WindowPlacement.Fullscreen }
                            .onFailure { BravaisLog.error("Entering window fullscreen failed", it) }
                    }
                    onDispose {
                        if (hostWindow != null && previous != null && hostWindow.placement == WindowPlacement.Fullscreen) {
                            runCatching { hostWindow.placement = previous }
                                .onFailure { BravaisLog.error("Restoring window placement failed", it) }
                        }
                    }
                }
                Dialog(
                    onDismissRequest = {
                        if (!controller.consumeBack()) controller.exitFullscreen()
                    },
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false,
                        usePlatformDefaultWidth = false,
                        scrimColor = Color.Transparent
                    )
                ) {
                    BravaisWall(controller, darkTheme)
                }
            } else {
                BravaisWall(controller, darkTheme)
            }
        }
    }
}

private fun findHostComposeWindow(): ComposeWindow? {
    val active = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
    if (active is ComposeWindow && active.isShowing) return active
    return Window.getWindows()
        .filterIsInstance<ComposeWindow>()
        .firstOrNull { it.isShowing }
}
