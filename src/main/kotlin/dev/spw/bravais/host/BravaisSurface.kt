@file:OptIn(androidx.compose.runtime.InternalComposeApi::class)

package dev.spw.bravais.host

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentComposer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.spw.bravais.BravaisController
import dev.spw.bravais.ui.BravaisWall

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
                // Full-window immersive overlay covering SPW's sidebar, caption bar, and mini-player
                // without touching ComposeWindow.placement (which conflicts with SPW's FluentLib DWM).
                Dialog(
                    onDismissRequest = {
                        if (!controller.consumeBack()) controller.exitFullscreen()
                    },
                    properties = DialogProperties(
                        dismissOnBackPress = true,
                        dismissOnClickOutside = false,
                        usePlatformDefaultWidth = false,
                        usePlatformInsets = false,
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
