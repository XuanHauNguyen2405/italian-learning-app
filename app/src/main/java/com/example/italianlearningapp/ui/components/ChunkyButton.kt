package com.example.italianlearningapp.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.italianlearningapp.ui.theme.ActionGreen
import com.example.italianlearningapp.ui.theme.ActionGreenDepth
import com.example.italianlearningapp.ui.theme.AppTheme
import com.example.italianlearningapp.ui.theme.OnActionGreen

/**
 * MochiMochi / Duolingo-inspired chunky 3D tactile button with a 4.dp bottom lip
 * that smoothly translates down on press with subtle haptic feedback.
 */
@Composable
fun ChunkyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = ActionGreen,
    depthColor: Color = ActionGreenDepth,
    contentColor: Color = OnActionGreen,
    borderColor: Color? = null,
    cornerRadius: Dp = 18.dp,
    depth: Dp = 4.dp,
    minHeight: Dp = 54.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    hapticEnabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val colors = AppTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val effectiveContainer = if (enabled) containerColor else colors.elevatedSurface
    val effectiveDepth = if (enabled) depthColor else colors.cardBorder
    val effectiveContent = if (enabled) contentColor else colors.textMuted
    val shape = RoundedCornerShape(cornerRadius)

    val pressOffset by animateDpAsState(
        targetValue = if (isPressed && enabled) depth else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "chunky_press_offset"
    )

    Box(
        modifier = modifier
            .heightIn(min = minHeight + depth)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    if (hapticEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            )
    ) {
        // 3D bottom lip / shadow layer
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = depth)
                .clip(shape)
                .background(effectiveDepth)
        )

        // Top face that smoothly slides down into the lip when pressed
        val topFaceModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(bottom = depth)
            .offset(y = pressOffset)
            .clip(shape)
            .background(effectiveContainer)
            .then(
                if (borderColor != null && enabled) {
                    Modifier.border(BorderStroke(1.5.dp, borderColor), shape)
                } else if (!enabled) {
                    Modifier.border(BorderStroke(1.dp, colors.cardBorder), shape)
                } else {
                    Modifier
                }
            )
            .padding(contentPadding)

        Row(
            modifier = topFaceModifier,
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(LocalContentColor provides effectiveContent) {
                ProvideTextStyle(MaterialTheme.typography.titleMedium) {
                    content()
                }
            }
        }
    }
}
