package com.example.ui.camera.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AspectRatioCategory
import com.example.data.model.AspectRatioOption
import com.example.data.model.FlashMode
import com.example.data.model.TimerOption
import com.example.data.model.TopControlMenu
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TopControlMenuPanel(
    activeMenu: TopControlMenu,
    flashMode: FlashMode,
    aspectRatio: AspectRatioOption,
    timerOption: TimerOption,
    isVideoMode: Boolean,
    onSelectFlash: (FlashMode) -> Unit,
    onSelectAspectRatio: (AspectRatioOption) -> Unit,
    onSelectTimer: (TimerOption) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = activeMenu != TopControlMenu.NONE,
        enter = fadeIn(tween(150)) +
            slideInVertically(tween(190)) { -it / 4 } +
            scaleIn(tween(190), initialScale = 0.96f),
        exit = fadeOut(tween(120)) +
            slideOutVertically(tween(140)) { -it / 5 } +
            scaleOut(tween(140), targetScale = 0.97f),
        modifier = modifier
    ) {
        Surface(
            color = GlassSurfaceElevated.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(0.8.dp, GlassBorderStrong),
            shadowElevation = 14.dp,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(180))
                .testTag("top_control_menu_panel")
        ) {
            AnimatedContent(
                targetState = activeMenu,
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                label = "top_menu_content"
            ) { menu ->
                when (menu) {
                    TopControlMenu.ASPECT_RATIO -> AspectRatioMenuContent(
                        selected = aspectRatio,
                        isVideoMode = isVideoMode,
                        onSelect = onSelectAspectRatio
                    )
                    TopControlMenu.TIMER -> TimerMenuContent(
                        selected = timerOption,
                        onSelect = onSelectTimer
                    )
                    TopControlMenu.FLASH -> FlashMenuContent(
                        selected = flashMode,
                        isVideoMode = isVideoMode,
                        onSelect = onSelectFlash
                    )
                    TopControlMenu.NONE -> Spacer(modifier = Modifier.height(0.dp))
                }
            }
        }
    }
}

@Composable
private fun AspectRatioMenuContent(
    selected: AspectRatioOption,
    isVideoMode: Boolean,
    onSelect: (AspectRatioOption) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val allOptions = AspectRatioOption.entries
    val listState = rememberLazyListState()
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "ratio_expand_chevron"
    )

    LaunchedEffect(selected, expanded) {
        if (!expanded) {
            val idx = allOptions.indexOf(selected).coerceAtLeast(0)
            listState.animateScrollToItem((idx - 1).coerceAtLeast(0))
        }
    }

    val titleRes = if (isVideoMode) R.string.top_menu_video_ratio_title else R.string.top_menu_photo_ratio_title
    val catLabel = aspectCategoryLabel(selected.category)
    val activeLabel = "${selected.label} · $catLabel"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
            MenuHeader(
                title = stringResource(titleRes),
                currentValue = activeLabel
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        AnimatedContent(
            targetState = expanded,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
            label = "ratio_layout_mode"
        ) { isExpanded ->
            if (!isExpanded) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(allOptions, key = { it.name }) { option ->
                        AspectRatioTile(
                            option = option,
                            selected = option == selected,
                            onClick = { onSelect(option) },
                            modifier = Modifier.width(66.dp)
                        )
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    AspectRatioGroupRow(
                        label = stringResource(R.string.ratio_cat_portrait),
                        options = allOptions.filter { it.category == AspectRatioCategory.PORTRAIT },
                        selected = selected,
                        onSelect = onSelect
                    )
                    AspectRatioGroupRow(
                        label = "${stringResource(R.string.ratio_cat_landscape)} & ${stringResource(R.string.ratio_cat_square)}",
                        options = allOptions.filter {
                            it.category == AspectRatioCategory.LANDSCAPE || it.category == AspectRatioCategory.SQUARE
                        },
                        selected = selected,
                        onSelect = onSelect
                    )
                    AspectRatioGroupRow(
                        label = "${stringResource(R.string.ratio_cat_cinema)} & ${stringResource(R.string.ratio_cat_full)}",
                        options = allOptions.filter {
                            it.category == AspectRatioCategory.CINEMA || it.category == AspectRatioCategory.FULL
                        },
                        selected = selected,
                        onSelect = onSelect
                    )
                }
            }
        }

        if (isVideoMode && selected.needsVideoMatteFrame) {
            Text(
                text = stringResource(R.string.ratio_video_matte_hint),
                style = TelemetryTextStyle.copy(
                    color = TextSecondary.copy(alpha = 0.85f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        // Expand / pull-down handle bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragAccum += dragAmount
                            if (dragAccum > 28f && !expanded) {
                                expanded = true
                                dragAccum = 0f
                            } else if (dragAccum < -28f && expanded) {
                                expanded = false
                                dragAccum = 0f
                            }
                        }
                    )
                }
                .clickable(role = Role.Button) { expanded = !expanded }
                .testTag("aspect_ratio_expand_toggle")
                .padding(vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(3.dp)
                    .background(GlassBorderStrong, RoundedCornerShape(99.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(if (expanded) R.string.ratio_collapse else R.string.ratio_expand_all),
                style = TelemetryTextStyle.copy(
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRot)
            )
        }
    }
}

@Composable
private fun AspectRatioGroupRow(
    label: String,
    options: List<AspectRatioOption>,
    selected: AspectRatioOption,
    onSelect: (AspectRatioOption) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            style = TelemetryTextStyle.copy(
                color = TextSecondary.copy(alpha = 0.8f),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp
            ),
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEach { option ->
                AspectRatioTile(
                    option = option,
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AspectRatioTile(
    option: AspectRatioOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cdLabel = "${option.label} ${aspectCategoryLabel(option.category)}"
    MenuOptionTile(
        selected = selected,
        label = option.label,
        contentDesc = "${stringResource(R.string.top_menu_aspect_ratio_title)}: $cdLabel",
        onClick = onClick,
        modifier = modifier.testTag("aspect_option_${option.name.lowercase()}"),
        icon = { tint ->
            AspectRatioGlyph(
                option = option,
                tint = tint,
                modifier = Modifier.size(26.dp)
            )
        }
    )
}

@Composable
private fun TimerMenuContent(
    selected: TimerOption,
    onSelect: (TimerOption) -> Unit
) {
    val currentText = when (selected) {
        TimerOption.OFF -> stringResource(R.string.timer_off)
        TimerOption.SEC_3 -> stringResource(R.string.timer_3s)
        TimerOption.SEC_5 -> stringResource(R.string.timer_5s)
        TimerOption.SEC_10 -> stringResource(R.string.timer_10s)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        MenuHeader(
            title = stringResource(R.string.top_menu_timer_title),
            currentValue = currentText
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TimerOption.entries.forEach { option ->
                val isSelected = option == selected
                val label = if (option == TimerOption.OFF) {
                    stringResource(R.string.timer_off)
                } else {
                    option.label
                }
                val cd = when (option) {
                    TimerOption.OFF -> stringResource(R.string.timer_off)
                    TimerOption.SEC_3 -> stringResource(R.string.timer_3s)
                    TimerOption.SEC_5 -> stringResource(R.string.timer_5s)
                    TimerOption.SEC_10 -> stringResource(R.string.timer_10s)
                }
                MenuOptionTile(
                    selected = isSelected,
                    label = label,
                    contentDesc = "${stringResource(R.string.top_menu_timer_title)}: $cd",
                    onClick = { onSelect(option) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("timer_option_${option.seconds}s"),
                    icon = { tint ->
                        if (option == TimerOption.OFF) {
                            Icon(
                                imageVector = Icons.Outlined.TimerOff,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(21.dp)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = option.seconds.toString(),
                                    style = TelemetryTextStyle.copy(
                                        color = tint,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FlashMenuContent(
    selected: FlashMode,
    isVideoMode: Boolean,
    onSelect: (FlashMode) -> Unit
) {
    val options = if (isVideoMode) {
        listOf(FlashMode.OFF, FlashMode.TORCH)
    } else {
        listOf(FlashMode.OFF, FlashMode.AUTO, FlashMode.ON, FlashMode.TORCH)
    }
    val currentText = flashLabel(selected)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        MenuHeader(
            title = stringResource(R.string.top_menu_flash_title),
            currentValue = currentText
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEach { mode ->
                val isSelected = mode == selected
                val label = flashLabel(mode)
                MenuOptionTile(
                    selected = isSelected,
                    label = label,
                    contentDesc = "${stringResource(R.string.top_menu_flash_title)}: $label",
                    onClick = { onSelect(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("flash_option_${mode.name.lowercase()}"),
                    icon = { tint ->
                        Icon(
                            imageVector = flashIconVector(mode),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun MenuHeader(
    title: String,
    currentValue: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = TelemetryTextStyle.copy(
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
        )
        Text(
            text = currentValue,
            style = TelemetryTextStyle.copy(
                color = AmberGold,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun MenuOptionTile(
    selected: Boolean,
    label: String,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AmberGold.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f),
        animationSpec = tween(150),
        label = "menu_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) AmberGold else GlassBorder,
        animationSpec = tween(150),
        label = "menu_tile_border"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) AmberGold else TextPrimary,
        animationSpec = tween(150),
        label = "menu_tile_tint"
    )

    val shape = RoundedCornerShape(12.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(bgColor)
            .border(width = if (selected) 1.dp else 0.6.dp, color = borderColor, shape = shape)
            .semantics(mergeDescendants = true) {
                contentDescription = contentDesc
                this.selected = selected
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.height(26.dp)
        ) {
            icon(contentTint)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = TelemetryTextStyle.copy(
                color = contentTint,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AspectRatioGlyph(
    option: AspectRatioOption,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 1.5.dp.toPx())
        val pad = 2.dp.toPx()
        val availW = size.width - pad * 2f
        val availH = size.height - pad * 2f
        val ratio = option.ratioValue
        val (rectW, rectH) = if (ratio == null) {
            (availW * 0.66f) to availH
        } else {
            val fitW = minOf(availW, availH * ratio)
            val fitH = fitW / ratio
            fitW to fitH
        }
        val left = (size.width - rectW) / 2f
        val top = (size.height - rectH) / 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(left, top),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = stroke
        )
        if (option == AspectRatioOption.FULL) {
            val innerPad = 2.6.dp.toPx()
            drawRoundRect(
                color = tint.copy(alpha = 0.25f),
                topLeft = Offset(left + innerPad, top + innerPad),
                size = Size(
                    (rectW - innerPad * 2f).coerceAtLeast(2f),
                    (rectH - innerPad * 2f).coerceAtLeast(2f)
                ),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun aspectCategoryLabel(category: AspectRatioCategory): String = when (category) {
    AspectRatioCategory.PORTRAIT -> stringResource(R.string.ratio_cat_portrait)
    AspectRatioCategory.SQUARE -> stringResource(R.string.ratio_cat_square)
    AspectRatioCategory.LANDSCAPE -> stringResource(R.string.ratio_cat_landscape)
    AspectRatioCategory.CINEMA -> stringResource(R.string.ratio_cat_cinema)
    AspectRatioCategory.FULL -> stringResource(R.string.ratio_cat_full)
}

@Composable
private fun flashLabel(mode: FlashMode): String = when (mode) {
    FlashMode.OFF -> stringResource(R.string.flash_off)
    FlashMode.AUTO -> stringResource(R.string.flash_auto)
    FlashMode.ON -> stringResource(R.string.flash_on)
    FlashMode.TORCH -> stringResource(R.string.flash_torch)
}

private fun flashIconVector(mode: FlashMode): ImageVector = when (mode) {
    FlashMode.OFF -> Icons.Filled.FlashOff
    FlashMode.AUTO -> Icons.Filled.FlashAuto
    FlashMode.ON -> Icons.Filled.FlashOn
    FlashMode.TORCH -> Icons.Filled.Highlight
}
