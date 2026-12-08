package com.example.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EnemyType
import com.example.data.InjuryStatus
import com.example.data.WeaponType
import kotlin.math.sin

fun DrawScope.drawArenaBattlefield(
    state: ArenaUiState,
    textMeasurer: TextMeasurer
) {
    val w = size.width
    val h = size.height

    // 1. Ground blood splatters on park pavement
    for (decal in state.groundDecals) {
        val alpha = (decal.life / decal.maxLife).coerceIn(0f, 1f) * 0.72f
        val rx = decal.radiusDp.dp.toPx() * decal.stretchX
        val ry = decal.radiusDp.dp.toPx() * 0.45f
        val cx = decal.x * w
        val cy = decal.y * h
        drawOval(
            color = Color(0xFF7F1D1D).copy(alpha = alpha),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        drawOval(
            color = Color(0xFFDC2626).copy(alpha = alpha * 0.7f),
            topLeft = Offset(cx - rx * 0.55f, cy - ry * 0.55f),
            size = Size(rx * 1.1f, ry * 1.1f)
        )
    }

    // 2. Depth-sorted enemies (higher Y drawn later = closer to foreground)
    val sortedEnemies = state.enemies.sortedBy { it.y }
    for (enemy in sortedEnemies) {
        val cx = enemy.x * w
        val cy = enemy.y * h
        val depthScale = 0.76f + enemy.y * 0.36f
        val unitRadius = 26.dp.toPx() * enemy.type.scaleFactor * depthScale
        val alpha = if (enemy.isDying) (enemy.deathTimer / 0.35f).coerceIn(0f, 1f) else 1f

        // Contact shadow on realistic stone plaza
        drawOval(
            color = Color.Black.copy(alpha = 0.36f * alpha),
            topLeft = Offset(cx - unitRadius * 0.85f, cy + unitRadius * 0.92f),
            size = Size(unitRadius * 1.7f, unitRadius * 0.34f)
        )

        when (enemy.type) {
            EnemyType.STICKMAN -> drawStickmanFighter(enemy, cx, cy, unitRadius, alpha)
            EnemyType.WIN_95 -> drawWin95Bfdi(enemy, cx, cy, unitRadius, alpha)
            EnemyType.WIN_XP -> drawWinXpBfdi(enemy, cx, cy, unitRadius, alpha)
            EnemyType.WIN_7 -> drawWin7Bfdi(enemy, cx, cy, unitRadius, alpha)
            EnemyType.WIN_11 -> drawWin11Bfdi(enemy, cx, cy, unitRadius, alpha)
            EnemyType.BSOD_BOSS -> drawBsodBossBfdi(enemy, cx, cy, unitRadius, alpha)
        }
    }

    // 3. Shot tracers & muzzle flash from left player vantage
    for (tracer in state.tracers) {
        val alpha = (tracer.life / tracer.maxLife).coerceIn(0f, 1f)
        val start = Offset(tracer.startX * w, tracer.startY * h)
        val end = Offset(tracer.endX * w, tracer.endY * h)
        val tracerColor = when (tracer.weapon) {
            WeaponType.RAIL_RIFLE -> Color(0xFF38BDF8)
            WeaponType.BLAST_LAUNCHER -> Color(0xFFF97316)
            WeaponType.SHOTGUN -> Color(0xFFFACC15)
            else -> Color(0xFFFEF08A)
        }
        drawLine(
            color = tracerColor.copy(alpha = alpha),
            start = start,
            end = end,
            strokeWidth = if (tracer.weapon == WeaponType.RAIL_RIFLE) 5.dp.toPx() else 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    if (state.muzzleFlashTimer > 0f) {
        val flashPos = Offset(0.08f * w, 0.72f * h)
        drawCircle(
            color = Color(0xFFFDE047).copy(alpha = 0.85f),
            radius = 18.dp.toPx(),
            center = flashPos
        )
        drawCircle(
            color = Color.White,
            radius = 9.dp.toPx(),
            center = flashPos
        )
    }

    // 4. Flying crimson blood droplets
    for (p in state.bloodParticles) {
        val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
        val color = if (p.isDarkDrop) Color(0xFF991B1B) else Color(0xFFEF4444)
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = p.radiusDp.dp.toPx(),
            center = Offset(p.x * w, p.y * h)
        )
    }

    // 5. Floating Health Status Popups above injured enemies
    for (enemy in sortedEnemies) {
        if (enemy.currentHp < enemy.maxHp || enemy.statusPopupTimer > 0f) {
            val cx = enemy.x * w
            val cy = enemy.y * h
            val depthScale = 0.76f + enemy.y * 0.36f
            val unitRadius = 26.dp.toPx() * enemy.type.scaleFactor * depthScale
            drawEnemyHealthStatusPopup(
                enemy = enemy,
                cx = cx.coerceIn(70.dp.toPx(), w - 70.dp.toPx()),
                topY = (cy - unitRadius * 1.45f).coerceAtLeast(52.dp.toPx()),
                textMeasurer = textMeasurer
            )
        }
    }

    // 6. Floating damage numbers
    for (dtText in state.damageTexts) {
        val alpha = (dtText.life / dtText.maxLife).coerceIn(0f, 1f)
        val layout = textMeasurer.measure(
            text = dtText.text,
            style = TextStyle(
                color = if (dtText.isCritical) Color(0xFFFACC15) else Color(0xFFFF6B6B),
                fontSize = if (dtText.isCritical) 15.sp else 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        val tx = (dtText.x * w - layout.size.width / 2f).coerceIn(8f, w - layout.size.width - 8f)
        val ty = (dtText.y * h).coerceAtLeast(24f)
        drawText(
            textLayoutResult = layout,
            topLeft = Offset(tx, ty),
            alpha = alpha
        )
    }

    // 7. Tactical crosshair reticle at aim position
    drawCrosshair(
        center = Offset(state.aimX * w, state.aimY * h),
        isFiring = state.isFiring,
        weapon = state.equippedWeapon
    )
}

private fun DrawScope.drawStickmanFighter(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    val stride = sin(enemy.animPhase) * r * 0.45f
    val hitTilt = if (enemy.hitFlashTimer > 0f) r * 0.18f else 0f
    val bodyColor = if (enemy.hitFlashTimer > 0f) Color(0xFFEF4444) else Color(0xFF0F172A)
    val outlineGlow = Color(0xFFF8FAFC).copy(alpha = 0.55f * alpha)
    val strokeW = r * 0.17f

    // Legs
    val hip = Offset(cx + hitTilt * 0.4f, cy + r * 0.35f)
    drawLine(bodyColor.copy(alpha = alpha), hip, Offset(cx - stride, cy + r * 0.98f), strokeW, StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), hip, Offset(cx + stride, cy + r * 0.98f), strokeW, StrokeCap.Round)

    // Torso
    val shoulder = Offset(cx + hitTilt, cy - r * 0.28f)
    drawLine(outlineGlow, shoulder, hip, strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), shoulder, hip, strokeW, StrokeCap.Round)

    // Arms (combat swing)
    val armWave = sin(enemy.animPhase * 1.4f) * r * 0.25f
    drawLine(bodyColor.copy(alpha = alpha), shoulder, Offset(cx - r * 0.52f, cy + armWave), strokeW * 0.85f, StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), shoulder, Offset(cx + r * 0.45f, cy - armWave * 0.5f), strokeW * 0.85f, StrokeCap.Round)

    // Head
    val headCenter = Offset(cx + hitTilt * 1.2f, cy - r * 0.58f)
    drawCircle(outlineGlow, r * 0.33f, headCenter)
    drawCircle(bodyColor.copy(alpha = alpha), r * 0.30f, headCenter)

    // Red headband + fierce eyes
    drawRect(
        color = Color(0xFFEF4444).copy(alpha = alpha),
        topLeft = Offset(headCenter.x - r * 0.28f, headCenter.y - r * 0.18f),
        size = Size(r * 0.56f, r * 0.10f)
    )
    if (enemy.isDying) {
        drawXEyes(headCenter, r * 0.14f, Color.White.copy(alpha = alpha))
    } else {
        drawCircle(Color.White.copy(alpha = alpha), r * 0.055f, Offset(headCenter.x - r * 0.11f, headCenter.y - r * 0.02f))
        drawCircle(Color.White.copy(alpha = alpha), r * 0.055f, Offset(headCenter.x + r * 0.05f, headCenter.y - r * 0.02f))
    }

    drawEnemyBloodMarks(enemy, cx, cy, r * 0.65f, alpha)
}

private fun DrawScope.drawWin95Bfdi(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    drawBfdiStickLimbs(cx, cy, r, enemy.animPhase, enemy.hitFlashTimer > 0f, alpha)

    val boxW = r * 1.56f
    val boxH = r * 1.38f
    val topLeft = Offset(cx - boxW / 2f, cy - boxH * 0.62f)

    // Classic Win95 gray window bevel
    val frameFill = if (enemy.hitFlashTimer > 0f) Color(0xFFFCA5A5) else Color(0xFFD4D0C8)
    drawRect(frameFill.copy(alpha = alpha), topLeft, Size(boxW, boxH))
    drawRect(Color.Black.copy(alpha = alpha), topLeft, Size(boxW, boxH), style = Stroke(2.2.dp.toPx()))

    // Classic navy title bar
    val titleH = boxH * 0.22f
    drawRect(
        Color(0xFF000080).copy(alpha = alpha),
        Offset(topLeft.x + 3f, topLeft.y + 3f),
        Size(boxW - 6f, titleH)
    )
    // Mini 4-pane 95 pixel badge in corner
    val badgeSize = titleH * 0.65f
    val bx = topLeft.x + 6f
    val by = topLeft.y + (titleH - badgeSize) / 2f + 2f
    drawFourPaneGrid(bx, by, badgeSize, alpha, Color(0xFFE11D48), Color(0xFF16A34A), Color(0xFF0284C7), Color(0xFFEAB308))

    // Wavy colorful 4-pane center body emblem (watermark style behind face)
    val emblemS = boxW * 0.44f
    drawFourPaneGrid(
        cx - emblemS / 2f,
        topLeft.y + titleH + boxH * 0.10f,
        emblemS,
        alpha * 0.85f,
        Color(0xFFEF4444),
        Color(0xFF22C55E),
        Color(0xFF3B82F6),
        Color(0xFFFACC15)
    )

    drawBfdiFace(cx, topLeft.y + titleH + boxH * 0.36f, r * 0.45f, enemy, alpha)
    drawDamageCracksAndBlood(enemy, topLeft, Size(boxW, boxH), cx, cy, r, alpha)
}

private fun DrawScope.drawWinXpBfdi(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    drawBfdiStickLimbs(cx, cy, r, enemy.animPhase, enemy.hitFlashTimer > 0f, alpha)

    val boxW = r * 1.58f
    val boxH = r * 1.42f
    val topLeft = Offset(cx - boxW / 2f, cy - boxH * 0.62f)
    val corner = CornerRadius(r * 0.18f, r * 0.18f)

    // XP Luna creamy body + royal blue top bar + green start pill
    val bodyFill = if (enemy.hitFlashTimer > 0f) Color(0xFFFCA5A5) else Color(0xFFECE9D8)
    drawRoundRect(bodyFill.copy(alpha = alpha), topLeft, Size(boxW, boxH), corner)
    drawRoundRect(
        Color(0xFF0054E3).copy(alpha = alpha),
        topLeft,
        Size(boxW, boxH * 0.25f),
        CornerRadius(r * 0.18f, r * 0.18f)
    )
    // Green XP accent bar at bottom
    drawRect(
        Color(0xFF3C9D30).copy(alpha = alpha),
        Offset(topLeft.x + 2f, topLeft.y + boxH - boxH * 0.14f),
        Size(boxW * 0.42f, boxH * 0.13f)
    )
    drawRoundRect(Color(0xFF003C9E).copy(alpha = alpha), topLeft, Size(boxW, boxH), corner, style = Stroke(2.4.dp.toPx()))

    // Glossy 4-pane wavy emblem
    val emblemS = boxW * 0.48f
    drawFourPaneGrid(
        cx - emblemS / 2f,
        topLeft.y + boxH * 0.30f,
        emblemS,
        alpha * 0.9f,
        Color(0xFFF04E23),
        Color(0xFF7FBA00),
        Color(0xFF00A4EF),
        Color(0xFFFFB900)
    )

    drawBfdiFace(cx, topLeft.y + boxH * 0.56f, r * 0.46f, enemy, alpha)
    drawDamageCracksAndBlood(enemy, topLeft, Size(boxW, boxH), cx, cy, r, alpha)
}

private fun DrawScope.drawWin7Bfdi(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    drawBfdiStickLimbs(cx, cy, r, enemy.animPhase, enemy.hitFlashTimer > 0f, alpha)

    val boxW = r * 1.60f
    val boxH = r * 1.46f
    val topLeft = Offset(cx - boxW / 2f, cy - boxH * 0.62f)
    val corner = CornerRadius(r * 0.24f, r * 0.24f)

    // Translucent Aero glass gradient
    val glassBrush = Brush.verticalGradient(
        colors = if (enemy.hitFlashTimer > 0f) {
            listOf(Color(0xFFFCA5A5).copy(alpha = alpha), Color(0xFFEF4444).copy(alpha = alpha))
        } else {
            listOf(Color(0xFFBAE6FD).copy(alpha = 0.94f * alpha), Color(0xFF38BDF8).copy(alpha = 0.88f * alpha))
        },
        startY = topLeft.y,
        endY = topLeft.y + boxH
    )
    drawRoundRect(glassBrush, topLeft, Size(boxW, boxH), corner)

    // Diagonal glass sheen
    val sheenPath = Path().apply {
        moveTo(topLeft.x + boxW * 0.08f, topLeft.y)
        lineTo(topLeft.x + boxW * 0.55f, topLeft.y)
        lineTo(topLeft.x + boxW * 0.22f, topLeft.y + boxH * 0.58f)
        lineTo(topLeft.x, topLeft.y + boxH * 0.35f)
        close()
    }
    drawPath(sheenPath, Color.White.copy(alpha = 0.35f * alpha))
    drawRoundRect(Color(0xFF0369A1).copy(alpha = alpha), topLeft, Size(boxW, boxH), corner, style = Stroke(2.4.dp.toPx()))

    // Glowing Aero orb badge
    val emblemS = boxW * 0.46f
    drawCircle(Color.White.copy(alpha = 0.35f * alpha), emblemS * 0.64f, Offset(cx, topLeft.y + boxH * 0.50f))
    drawFourPaneGrid(
        cx - emblemS / 2f,
        topLeft.y + boxH * 0.26f,
        emblemS,
        alpha * 0.92f,
        Color(0xFFEF4444),
        Color(0xFF22C55E),
        Color(0xFF0EA5E9),
        Color(0xFFFACC15)
    )

    drawBfdiFace(cx, topLeft.y + boxH * 0.54f, r * 0.45f, enemy, alpha)
    drawDamageCracksAndBlood(enemy, topLeft, Size(boxW, boxH), cx, cy, r, alpha)
}

private fun DrawScope.drawWin11Bfdi(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    drawBfdiStickLimbs(cx, cy, r, enemy.animPhase, enemy.hitFlashTimer > 0f, alpha)

    val boxW = r * 1.48f
    val boxH = r * 1.44f
    val topLeft = Offset(cx - boxW / 2f, cy - boxH * 0.62f)
    val corner = CornerRadius(r * 0.26f, r * 0.26f)

    // Sleek Win 11 centered sky-blue mica four-square body
    val micaBrush = Brush.linearGradient(
        colors = if (enemy.hitFlashTimer > 0f) {
            listOf(Color(0xFFF87171).copy(alpha = alpha), Color(0xFFDC2626).copy(alpha = alpha))
        } else {
            listOf(Color(0xFF38BDF8).copy(alpha = alpha), Color(0xFF0284C7).copy(alpha = alpha))
        },
        start = topLeft,
        end = Offset(topLeft.x + boxW, topLeft.y + boxH)
    )
    drawRoundRect(micaBrush, topLeft, Size(boxW, boxH), corner)

    // Crisp Win11 white cross divider creating 4 sharp squares
    val lineColor = Color(0xFFE0F2FE).copy(alpha = 0.72f * alpha)
    drawLine(
        color = lineColor,
        start = Offset(cx, topLeft.y + 4f),
        end = Offset(cx, topLeft.y + boxH - 4f),
        strokeWidth = 2.6.dp.toPx()
    )
    drawLine(
        color = lineColor,
        start = Offset(topLeft.x + 4f, topLeft.y + boxH * 0.5f),
        end = Offset(topLeft.x + boxW - 4f, topLeft.y + boxH * 0.5f),
        strokeWidth = 2.6.dp.toPx()
    )
    drawRoundRect(Color(0xFF0F172A).copy(alpha = alpha), topLeft, Size(boxW, boxH), corner, style = Stroke(2.2.dp.toPx()))

    drawBfdiFace(cx, topLeft.y + boxH * 0.52f, r * 0.45f, enemy, alpha)
    drawDamageCracksAndBlood(enemy, topLeft, Size(boxW, boxH), cx, cy, r, alpha)
}

private fun DrawScope.drawBsodBossBfdi(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    drawBfdiStickLimbs(cx, cy, r * 1.05f, enemy.animPhase, enemy.hitFlashTimer > 0f, alpha)

    val boxW = r * 1.85f
    val boxH = r * 1.52f
    val topLeft = Offset(cx - boxW / 2f, cy - boxH * 0.62f)

    // Deep BSOD Crash Blue body
    val bodyColor = if (enemy.hitFlashTimer > 0f) Color(0xFFDC2626) else Color(0xFF1D4ED8)
    drawRoundRect(bodyColor.copy(alpha = alpha), topLeft, Size(boxW, boxH), CornerRadius(r * 0.14f, r * 0.14f))
    // Error header bar
    drawRect(
        Color(0xFF991B1B).copy(alpha = alpha),
        topLeft,
        Size(boxW, boxH * 0.22f)
    )
    drawRoundRect(Color(0xFFF8FAFC).copy(alpha = alpha), topLeft, Size(boxW, boxH), CornerRadius(r * 0.14f, r * 0.14f), style = Stroke(3.dp.toPx()))

    // Warning triangle icon
    val triX = topLeft.x + boxW * 0.18f
    val triY = topLeft.y + boxH * 0.42f
    val triPath = Path().apply {
        moveTo(triX, triY - r * 0.22f)
        lineTo(triX + r * 0.20f, triY + r * 0.16f)
        lineTo(triX - r * 0.20f, triY + r * 0.16f)
        close()
    }
    drawPath(triPath, Color(0xFFFACC15).copy(alpha = alpha))

    drawBfdiFace(cx + r * 0.12f, topLeft.y + boxH * 0.56f, r * 0.52f, enemy, alpha, isBoss = true)
    drawDamageCracksAndBlood(enemy, topLeft, Size(boxW, boxH), cx, cy, r, alpha)
}

private fun DrawScope.drawBfdiStickLimbs(
    cx: Float,
    cy: Float,
    r: Float,
    animPhase: Float,
    isFlashing: Boolean,
    alpha: Float
) {
    val limbColor = if (isFlashing) Color(0xFF991B1B) else Color(0xFF090D16)
    val limbW = (r * 0.11f).coerceAtLeast(2.5.dp.toPx())
    val stride = sin(animPhase) * r * 0.36f
    val armWave = sin(animPhase * 1.2f) * r * 0.28f

    // Stick legs
    drawLine(limbColor.copy(alpha = alpha), Offset(cx - r * 0.28f, cy + r * 0.42f), Offset(cx - r * 0.34f - stride, cy + r * 0.98f), limbW, StrokeCap.Round)
    drawLine(limbColor.copy(alpha = alpha), Offset(cx + r * 0.28f, cy + r * 0.42f), Offset(cx + r * 0.34f + stride, cy + r * 0.98f), limbW, StrokeCap.Round)

    // Stick feet
    drawCircle(limbColor.copy(alpha = alpha), limbW * 0.85f, Offset(cx - r * 0.34f - stride, cy + r * 0.98f))
    drawCircle(limbColor.copy(alpha = alpha), limbW * 0.85f, Offset(cx + r * 0.34f + stride, cy + r * 0.98f))

    // Stick arms
    drawLine(limbColor.copy(alpha = alpha), Offset(cx - r * 0.72f, cy - r * 0.05f), Offset(cx - r * 1.02f, cy - r * 0.16f + armWave), limbW, StrokeCap.Round)
    drawLine(limbColor.copy(alpha = alpha), Offset(cx + r * 0.72f, cy - r * 0.05f), Offset(cx + r * 1.02f, cy - r * 0.16f - armWave), limbW, StrokeCap.Round)
}

private fun DrawScope.drawFourPaneGrid(
    x: Float,
    y: Float,
    sizePx: Float,
    alpha: Float,
    tl: Color,
    tr: Color,
    bl: Color,
    br: Color
) {
    val half = sizePx * 0.46f
    val gap = sizePx * 0.08f
    drawRect(tl.copy(alpha = alpha), Offset(x, y), Size(half, half))
    drawRect(tr.copy(alpha = alpha), Offset(x + half + gap, y), Size(half, half))
    drawRect(bl.copy(alpha = alpha), Offset(x, y + half + gap), Size(half, half))
    drawRect(br.copy(alpha = alpha), Offset(x + half + gap, y + half + gap), Size(half, half))
}

private fun DrawScope.drawBfdiFace(
    cx: Float,
    cy: Float,
    faceScale: Float,
    enemy: ActiveEnemy,
    alpha: Float,
    isBoss: Boolean = false
) {
    val eyeOffsetX = faceScale * 0.42f
    val eyeY = cy - faceScale * 0.20f

    if (enemy.isDying) {
        drawXEyes(Offset(cx, eyeY), faceScale * 0.24f, Color.Black.copy(alpha = alpha), spread = eyeOffsetX)
    } else {
        // Classic BFDI white oval eyes + black outline + pupils
        val eyeRx = faceScale * 0.20f
        val eyeRy = faceScale * 0.27f
        for (sign in listOf(-1f, 1f)) {
            val ex = cx + sign * eyeOffsetX
            drawOval(
                color = Color.White.copy(alpha = alpha),
                topLeft = Offset(ex - eyeRx, eyeY - eyeRy),
                size = Size(eyeRx * 2f, eyeRy * 2f)
            )
            drawOval(
                color = Color.Black.copy(alpha = alpha),
                topLeft = Offset(ex - eyeRx, eyeY - eyeRy),
                size = Size(eyeRx * 2f, eyeRy * 2f),
                style = Stroke(1.8.dp.toPx())
            )
            drawCircle(
                color = Color.Black.copy(alpha = alpha),
                radius = eyeRx * 0.48f,
                center = Offset(ex - eyeRx * 0.15f, eyeY)
            )
        }

        // Angry / panicked eyebrows when injured or boss
        if (enemy.currentHp < enemy.maxHp || isBoss) {
            drawLine(
                color = Color.Black.copy(alpha = alpha),
                start = Offset(cx - eyeOffsetX - eyeRx, eyeY - eyeRy * 1.15f),
                end = Offset(cx - eyeOffsetX + eyeRx * 0.8f, eyeY - eyeRy * 0.72f),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.Black.copy(alpha = alpha),
                start = Offset(cx + eyeOffsetX + eyeRx, eyeY - eyeRy * 1.15f),
                end = Offset(cx + eyeOffsetX - eyeRx * 0.8f, eyeY - eyeRy * 0.72f),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }

    // Mouth: cheerful grin when healthy, open panicked grimace when injured
    val mouthY = cy + faceScale * 0.28f
    val mouthW = faceScale * 0.56f
    if (enemy.currentHp < enemy.maxHp || enemy.hitFlashTimer > 0f) {
        drawRoundRect(
            color = Color(0xFF1E0808).copy(alpha = alpha),
            topLeft = Offset(cx - mouthW * 0.5f, mouthY - faceScale * 0.14f),
            size = Size(mouthW, faceScale * 0.30f),
            cornerRadius = CornerRadius(faceScale * 0.12f, faceScale * 0.12f)
        )
        drawRect(
            color = Color.White.copy(alpha = alpha),
            topLeft = Offset(cx - mouthW * 0.38f, mouthY - faceScale * 0.12f),
            size = Size(mouthW * 0.76f, faceScale * 0.09f)
        )
    } else {
        val smile = Path().apply {
            moveTo(cx - mouthW * 0.45f, mouthY - faceScale * 0.05f)
            quadraticTo(cx, mouthY + faceScale * 0.26f, cx + mouthW * 0.45f, mouthY - faceScale * 0.05f)
        }
        drawPath(
            path = smile,
            color = Color.Black.copy(alpha = alpha),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawXEyes(
    center: Offset,
    size: Float,
    color: Color,
    spread: Float = size * 1.25f
) {
    for (sign in listOf(-1f, 1f)) {
        val ex = center.x + sign * spread
        drawLine(color, Offset(ex - size, center.y - size), Offset(ex + size, center.y + size), 2.2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(ex + size, center.y - size), Offset(ex - size, center.y + size), 2.2.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.drawDamageCracksAndBlood(
    enemy: ActiveEnemy,
    topLeft: Offset,
    boxSize: Size,
    cx: Float,
    cy: Float,
    r: Float,
    alpha: Float
) {
    if (enemy.hpFraction < 0.75f) {
        val crackPath = Path().apply {
            moveTo(topLeft.x + boxSize.width * 0.15f, topLeft.y + boxSize.height * 0.22f)
            lineTo(topLeft.x + boxSize.width * 0.32f, topLeft.y + boxSize.height * 0.44f)
            lineTo(topLeft.x + boxSize.width * 0.24f, topLeft.y + boxSize.height * 0.65f)
        }
        drawPath(crackPath, Color(0xFF0F172A).copy(alpha = 0.85f * alpha), style = Stroke(1.8.dp.toPx()))
    }
    if (enemy.hpFraction < 0.40f) {
        val crackPath2 = Path().apply {
            moveTo(topLeft.x + boxSize.width * 0.84f, topLeft.y + boxSize.height * 0.18f)
            lineTo(topLeft.x + boxSize.width * 0.66f, topLeft.y + boxSize.height * 0.48f)
            lineTo(topLeft.x + boxSize.width * 0.78f, topLeft.y + boxSize.height * 0.78f)
        }
        drawPath(crackPath2, Color(0xFF0F172A).copy(alpha = 0.9f * alpha), style = Stroke(2.dp.toPx()))
    }
    drawEnemyBloodMarks(enemy, cx, cy, r * 0.7f, alpha)
}

private fun DrawScope.drawEnemyBloodMarks(
    enemy: ActiveEnemy,
    cx: Float,
    cy: Float,
    spread: Float,
    alpha: Float
) {
    val marks = enemy.bloodMarkCount.coerceAtMost(5)
    val offsets = listOf(
        Offset(-0.32f, -0.18f),
        Offset(0.28f, 0.10f),
        Offset(-0.12f, 0.26f),
        Offset(0.35f, -0.25f),
        Offset(0.05f, -0.35f)
    )
    for (i in 0 until marks) {
        val o = offsets[i]
        val pos = Offset(cx + o.x * spread, cy + o.y * spread)
        drawCircle(Color(0xFFDC2626).copy(alpha = 0.88f * alpha), spread * 0.14f, pos)
        drawLine(
            color = Color(0xFF991B1B).copy(alpha = 0.82f * alpha),
            start = pos,
            end = Offset(pos.x, pos.y + spread * 0.24f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawEnemyHealthStatusPopup(
    enemy: ActiveEnemy,
    cx: Float,
    topY: Float,
    textMeasurer: TextMeasurer
) {
    val status = enemy.injuryStatus
    val statusColor = when (status) {
        InjuryStatus.HEALTHY -> Color(0xFF10B981)
        InjuryStatus.INJURED -> Color(0xFFF59E0B)
        InjuryStatus.BLEEDING -> Color(0xFFF97316)
        InjuryStatus.CRITICAL -> Color(0xFFEF4444)
    }

    val headerText = "${enemy.type.shortTag} • ${status.label}"
    val hpText = "${enemy.currentHp}/${enemy.maxHp} HP"

    val headerLayout = textMeasurer.measure(
        text = headerText,
        style = TextStyle(
            color = statusColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    )
    val hpLayout = textMeasurer.measure(
        text = hpText,
        style = TextStyle(
            color = Color(0xFFF8FAFC),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    )

    val cardW = maxOf(headerLayout.size.width, hpLayout.size.width).toFloat() + 18.dp.toPx()
    val cardH = 34.dp.toPx()
    val cardLeft = cx - cardW / 2f
    val cardTop = topY - cardH

    // Floating popup card background
    drawRoundRect(
        color = Color(0xEB0F172A),
        topLeft = Offset(cardLeft, cardTop),
        size = Size(cardW, cardH),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
    )
    drawRoundRect(
        color = statusColor.copy(alpha = 0.9f),
        topLeft = Offset(cardLeft, cardTop),
        size = Size(cardW, cardH),
        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
        style = Stroke(1.3.dp.toPx())
    )

    // Header label (e.g. "WIN XP • BLEEDING")
    drawText(
        textLayoutResult = headerLayout,
        topLeft = Offset(cardLeft + 9.dp.toPx(), cardTop + 3.dp.toPx())
    )

    // HP Bar track + fill
    val barLeft = cardLeft + 9.dp.toPx()
    val barTop = cardTop + 17.dp.toPx()
    val barW = cardW - 18.dp.toPx()
    val barH = 4.5.dp.toPx()
    drawRoundRect(
        color = Color(0xFF334155),
        topLeft = Offset(barLeft, barTop),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )
    if (enemy.hpFraction > 0f) {
        drawRoundRect(
            color = statusColor,
            topLeft = Offset(barLeft, barTop),
            size = Size(barW * enemy.hpFraction, barH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
    }

    // Numeric HP row
    drawText(
        textLayoutResult = hpLayout,
        topLeft = Offset(barLeft, barTop + 5.dp.toPx())
    )
}

private fun DrawScope.drawCrosshair(
    center: Offset,
    isFiring: Boolean,
    weapon: WeaponType
) {
    val ringColor = if (isFiring) Color(0xFFEF4444) else Color(0xFF38BDF8)
    val radius = when (weapon) {
        WeaponType.SHOTGUN -> 24.dp.toPx()
        WeaponType.BLAST_LAUNCHER -> 28.dp.toPx()
        else -> 17.dp.toPx()
    }
    drawCircle(
        color = ringColor.copy(alpha = 0.85f),
        radius = radius,
        center = center,
        style = Stroke(2.dp.toPx())
    )
    val tick = 7.dp.toPx()
    drawLine(ringColor, Offset(center.x - radius - tick, center.y), Offset(center.x - radius + 3f, center.y), 2.dp.toPx(), StrokeCap.Round)
    drawLine(ringColor, Offset(center.x + radius - 3f, center.y), Offset(center.x + radius + tick, center.y), 2.dp.toPx(), StrokeCap.Round)
    drawLine(ringColor, Offset(center.x, center.y - radius - tick), Offset(center.x, center.y - radius + 3f), 2.dp.toPx(), StrokeCap.Round)
    drawLine(ringColor, Offset(center.x, center.y + radius - 3f), Offset(center.x, center.y + radius + tick), 2.dp.toPx(), StrokeCap.Round)
    drawCircle(Color.White, 2.5.dp.toPx(), center)
}
