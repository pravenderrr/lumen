package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.ui.theme.MotionTokens
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.applePressScale

/**
 * Cadence-style Organize button with minimum 48dp touch target, haptic tap, and subtle
 * crimson indicator dot when a non-default sort is active.
 */
@Composable
fun OrganizeButton(
    onClick: () -> Unit,
    isActive: Boolean = false,
    useSwapIcon: Boolean = false,
    contentDescription: String = "Organize and sort",
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Box(modifier = modifier) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            modifier = Modifier.testTag("organize_button"),
        ) {
            Icon(
                imageVector = if (useSwapIcon) Icons.Rounded.SwapVert else Icons.Rounded.Tune,
                contentDescription = contentDescription,
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(7.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}

/**
 * Reusable frosted-glass Organize & Sort ModalBottomSheet.
 * Supports Sort By selection, Ascending/Descending toggle, optional Pin/Unpin action,
 * Reorder Mode toggle, and Multi-Select Mode toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizeBottomSheet(
    title: String,
    sortOptions: List<SortOption>,
    currentSort: SortPreference,
    onSelectSort: (SortPreference) -> Unit,
    onDismiss: () -> Unit,
    isPinned: Boolean? = null,
    pinLabel: String = if (isPinned == true) "Unpin" else "Pin to top",
    onTogglePin: (() -> Unit)? = null,
    showReorderToggle: Boolean = false,
    isReorderMode: Boolean = false,
    onToggleReorderMode: (() -> Unit)? = null,
    showMultiSelectToggle: Boolean = false,
    multiSelectLabel: String = "Select Multiple",
    onEnterMultiSelect: (() -> Unit)? = null,
    showDirectionToggle: Boolean = true,
    extraActionLabel: String? = null,
    extraActionIcon: ImageVector? = null,
    onExtraAction: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier.testTag("organize_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close organize sheet")
                }
            }

            if (sortOptions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Sort By",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (showDirectionToggle && currentSort.option != SortOption.CUSTOM_ORDER) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSort(currentSort.copy(ascending = !currentSort.ascending))
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = extras.crimsonSoft,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (currentSort.ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    contentDescription = if (currentSort.ascending) "Ascending" else "Descending",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (currentSort.ascending) "Ascending" else "Descending",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sortOptions.forEach { option ->
                        val selected = currentSort.option == option
                        val isExplicitDirection = option == SortOption.NEWEST_TO_OLDEST ||
                            option == SortOption.OLDEST_TO_NEWEST ||
                            option == SortOption.DURATION ||
                            option == SortOption.DURATION_SHORTEST ||
                            option == SortOption.TITLE_AZ ||
                            option == SortOption.TITLE_ZA
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val defaultAsc = option == SortOption.TITLE_AZ ||
                                    option == SortOption.CHANNEL_AZ ||
                                    option == SortOption.OLDEST_TO_NEWEST ||
                                    option == SortOption.DURATION_SHORTEST ||
                                    option == SortOption.CUSTOM_ORDER
                                val nextPref = if (showDirectionToggle && selected && option != SortOption.CUSTOM_ORDER && !isExplicitDirection) {
                                    currentSort.copy(ascending = !currentSort.ascending)
                                } else {
                                    SortPreference(option, defaultAsc)
                                }
                                onSelectSort(nextPref)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = 0.5.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else extras.glassHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val hasActions = (onTogglePin != null && isPinned != null) ||
                (showReorderToggle && onToggleReorderMode != null) ||
                (showMultiSelectToggle && onEnterMultiSelect != null) ||
                (extraActionLabel != null && onExtraAction != null)

            if (hasActions) {
                HorizontalDivider(color = extras.glassHairline, thickness = 0.5.dp)
                Text(
                    text = "Actions",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (onTogglePin != null && isPinned != null) {
                    OrganizeActionRow(
                        icon = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        label = pinLabel,
                        active = isPinned,
                        onClick = {
                            onTogglePin()
                            onDismiss()
                        },
                    )
                }
                if (showReorderToggle && onToggleReorderMode != null) {
                    OrganizeActionRow(
                        icon = Icons.Rounded.Reorder,
                        label = if (isReorderMode) "Exit Reorder Mode" else "Reorder Items",
                        active = isReorderMode,
                        onClick = {
                            onToggleReorderMode()
                            onDismiss()
                        },
                    )
                }
                if (showMultiSelectToggle && onEnterMultiSelect != null) {
                    OrganizeActionRow(
                        icon = Icons.Outlined.CheckBox,
                        label = multiSelectLabel,
                        active = false,
                        onClick = {
                            onEnterMultiSelect()
                            onDismiss()
                        },
                    )
                }
                if (extraActionLabel != null && onExtraAction != null) {
                    OrganizeActionRow(
                        icon = extraActionIcon ?: Icons.Rounded.Tune,
                        label = extraActionLabel,
                        active = false,
                        onClick = {
                            onExtraAction()
                            onDismiss()
                        },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Done", color = Color.White)
            }
        }
    }
}

@Composable
private fun OrganizeActionRow(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val extras = LocalLumenExtras.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, extras.glassHairline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

data class BatchAction(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Floating frosted-glass batch action bar shown during multi-select mode.
 */
@Composable
fun BatchActionBar(
    selectedCount: Int,
    actions: List<BatchAction>,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    allSelected: Boolean = false,
    onToggleSelectAll: (() -> Unit)? = null,
    bottomClearance: Dp = 0.dp,
) {
    val extras = LocalLumenExtras.current
    val useHorizontalScroll = actions.size > 4
    AnimatedVisibility(
        visible = true,
        enter = slideInVertically(
            animationSpec = MotionTokens.SmoothIntOffsetSpring,
            initialOffsetY = { it },
        ) + fadeIn(MotionTokens.enterTween(MotionTokens.CONTENT_MS)),
        exit = slideOutVertically(
            animationSpec = MotionTokens.exitTween(MotionTokens.CONTENT_EXIT_MS),
            targetOffsetY = { it },
        ) + fadeOut(MotionTokens.exitTween(MotionTokens.CONTENT_EXIT_MS)),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent,
            border = BorderStroke(0.5.dp, extras.glassHairline),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .let { base ->
                    if (bottomClearance > 0.dp) base.padding(bottom = bottomClearance)
                    else base.navigationBarsPadding()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                extras.glassScrim.copy(alpha = 0.94f),
                                extras.glassScrim.copy(alpha = 0.98f),
                            ),
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$selectedCount selected",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onToggleSelectAll != null) {
                            TextButton(
                                onClick = onToggleSelectAll,
                                modifier = Modifier.testTag("batch_select_all_button"),
                            ) {
                                Text(if (allSelected) "Deselect All" else "Select All")
                            }
                        }
                        TextButton(onClick = onCancel) {
                            Text("Cancel")
                        }
                    }
                }
                Row(
                    modifier = if (useHorizontalScroll) {
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    actions.forEach { action ->
                        val chipModifier = if (useHorizontalScroll) {
                            Modifier.heightIn(min = 48.dp)
                        } else {
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        }
                        Surface(
                            onClick = action.onClick,
                            enabled = selectedCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            color = if (action.isDestructive) {
                                extras.crimsonSoft
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = BorderStroke(0.5.dp, extras.glassHairline),
                            modifier = chipModifier.testTag("batch_action_${action.label.lowercase().replace(" ", "_").replace("/", "_")}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (useHorizontalScroll) 14.dp else 8.dp,
                                    vertical = 10.dp,
                                ),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = action.label,
                                    tint = if (action.isDestructive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (action.isDestructive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
