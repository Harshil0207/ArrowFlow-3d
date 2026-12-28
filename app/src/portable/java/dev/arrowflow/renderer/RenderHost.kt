package dev.arrowflow.renderer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable fun RenderHost(scene: BoardScene, modifier: Modifier, tilt: Float) = PortableView(scene,modifier,tilt)
