package com.pixgo.app.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

internal fun Modifier.verticalDirectionDragSelect(
    itemBounds: Map<String, Rect>,
    itemOrder: List<String>,
    coordinatesProvider: () -> LayoutCoordinates?,
    onSelectionChange: (String, Boolean) -> Unit
): Modifier {
    return pointerInput(itemBounds, itemOrder) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val coordinates = coordinatesProvider() ?: return@awaitEachGesture
            val startPath = hitTestDragSelectionItem(
                itemBounds = itemBounds,
                itemOrder = itemOrder,
                rootPosition = coordinates.localToRoot(longPress.position)
            ) ?: return@awaitEachGesture
            var lastPosition = longPress.position
            val appliedSelections = mutableSetOf<String>()

            fun applySelection(path: String) {
                if (appliedSelections.add(path)) {
                    onSelectionChange(path, true)
                }
            }

            fun applySelectionAlongPath(from: Offset, to: Offset) {
                hitTestDragSelectionItemsAlongPath(
                    itemBounds = itemBounds,
                    itemOrder = itemOrder,
                    coordinates = coordinates,
                    fromLocalPosition = from,
                    toLocalPosition = to
                ).forEach { path ->
                    applySelection(path)
                }
            }

            applySelection(startPath)
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                    ?: event.changes.firstOrNull()
                    ?: break
                if (!change.pressed) break

                applySelectionAlongPath(lastPosition, change.position)
                hitTestDragSelectionItem(
                    itemBounds = itemBounds,
                    itemOrder = itemOrder,
                    rootPosition = coordinates.localToRoot(change.position)
                )?.let(::applySelection)
                lastPosition = change.position
                change.consume()
            }
        }
    }
}

private fun hitTestDragSelectionItemsAlongPath(
    itemBounds: Map<String, Rect>,
    itemOrder: List<String>,
    coordinates: LayoutCoordinates,
    fromLocalPosition: Offset,
    toLocalPosition: Offset
): List<String> {
    val distance = hypot(
        x = (toLocalPosition.x - fromLocalPosition.x).toDouble(),
        y = (toLocalPosition.y - fromLocalPosition.y).toDouble()
    ).toFloat()
    val steps = max(1, ceil(distance / DragSelectionSampleStepPx).toInt())
    val selected = linkedSetOf<String>()
    for (index in 0..steps) {
        val fraction = index / steps.toFloat()
        val localPosition = Offset(
            x = fromLocalPosition.x + (toLocalPosition.x - fromLocalPosition.x) * fraction,
            y = fromLocalPosition.y + (toLocalPosition.y - fromLocalPosition.y) * fraction
        )
        hitTestDragSelectionItem(
            itemBounds = itemBounds,
            itemOrder = itemOrder,
            rootPosition = coordinates.localToRoot(localPosition)
        )?.let(selected::add)
    }
    return selected.toList()
}

private fun hitTestDragSelectionItem(
    itemBounds: Map<String, Rect>,
    itemOrder: List<String>,
    rootPosition: Offset
): String? {
    return itemOrder.firstOrNull { path ->
        itemBounds[path]?.contains(rootPosition) == true
    }
}

private const val DragSelectionSampleStepPx = 12f
