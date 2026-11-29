package com.game.slg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 명부 검색 입력줄 — v0.12.0
 *
 * 영웅 303명 · 리더 수십 명 명부에서 찾는 일이 잦아, 탭 위에 한 줄 검색창을 둔다.
 * 입력하는 즉시 걸러지고(컴포즈 상태), 「✕」로 한 번에 지운다.
 */
@Composable
fun SlgSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accent: Color = SlgColors.Steel,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(SlgColors.SurfaceAlt)
            .border(
                1.dp,
                if (value.isBlank()) SlgColors.Line.copy(alpha = 0.7f) else accent.copy(alpha = 0.75f),
                RoundedCornerShape(50)
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("🔍", fontSize = SlgType.LABEL)
        Spacer(Modifier.width(7.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    color = SlgColors.Muted,
                    fontSize = SlgType.LABEL,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = SlgColors.Text,
                    fontSize = SlgType.LABEL,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SlgColors.Surface)
                    .clickable { onValueChange("") }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("✕", color = SlgColors.Muted, fontSize = SlgType.MICRO, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** 선택형 칩 — 정렬·필터 한 줄에 쓴다 */
@Composable
fun SlgChoiceChip(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent.copy(alpha = 0.24f) else SlgColors.SurfaceAlt)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.8f) else SlgColors.Line,
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) accent else SlgColors.Muted,
            fontSize = SlgType.MICRO,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** 칩 묶음 — 가로 스크롤 없이 줄바꿈으로 놓는다(항목이 적을 때) */
@Composable
fun SlgChipRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}
