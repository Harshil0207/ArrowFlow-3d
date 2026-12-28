package dev.arrowflow.renderer

import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import dev.arrowflow.domain.GameBoard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun BoardViewport(board: GameBoard, modifier: Modifier, selected: Int? = null,
                              cameraTilt: Float? = null, piece:dev.arrowflow.domain.Piece=dev.arrowflow.domain.Piece.Classic) {
    val target = cameraTilt?.coerceIn(0f,.85f) ?: if (board.depth > 1) .62f else .19f
    val tilt by animateFloatAsState(target,tween(320),label = "Board tilt")
    val adapter = remember(piece) { SceneAdapter(piece) }
    val snapshot by produceState<BoardScene?>(null, board, selected, adapter) {
        value = withContext(Dispatchers.Default) { adapter.snapshot(board,selected) }
    }
    snapshot?.let { scene -> key(scene) { RenderHost(scene,modifier,tilt) } }
}
