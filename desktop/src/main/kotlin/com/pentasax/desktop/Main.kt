package com.pentasax.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.Alignment
import com.pentasax.desktop.ui.DesktopApp

fun main() = application {
    val windowState = rememberWindowState(
        size = DpSize(1240.dp, 820.dp),
        position = WindowPosition(Alignment.Center)
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Penta Sax — Estudio de Escritorio"
    ) {
        DesktopApp()
    }
}
