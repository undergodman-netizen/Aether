package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun AdjustableSplitScreen(
    isHorizontal: Boolean,
    initialRatio: Float = 0.5f,
    firstPane: @Composable () -> Unit,
    secondPane: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var splitRatio by remember { mutableFloatStateOf(initialRatio.coerceIn(0.28f, 0.72f)) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalPx = with(density) {
            if (isHorizontal) maxWidth.toPx() else maxHeight.toPx()
        }.coerceAtLeast(1f)

        if (isHorizontal) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(splitRatio)
                        .fillMaxHeight()
                ) {
                    firstPane()
                }

                // 24dp visible hit rail with centered subtle pill handle
                Box(
                    modifier = Modifier
                        .width(20.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface)
                        .pointerInput(totalPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                splitRatio = (splitRatio + dragAmount.x / totalPx).coerceIn(0.28f, 0.72f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { splitRatio = 0.5f })
                        }
                        .testTag("split_handle_horizontal"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f - splitRatio)
                        .fillMaxHeight()
                ) {
                    secondPane()
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(splitRatio)
                        .fillMaxWidth()
                ) {
                    firstPane()
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .pointerInput(totalPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                splitRatio = (splitRatio + dragAmount.y / totalPx).coerceIn(0.28f, 0.72f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { splitRatio = 0.5f })
                        }
                        .testTag("split_handle_vertical"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f - splitRatio)
                        .fillMaxWidth()
                ) {
                    secondPane()
                }
            }
        }
    }
}
