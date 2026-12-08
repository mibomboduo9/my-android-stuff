package com.example.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EnemyType
import com.example.data.InjuryStatus
import com.example.data.WeaponType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun computeCameraOrigin(
    state: SandboxWorldState,
    viewportW: Float,
    viewportH: Float
): Offset {
    val camX = (state.playerX - viewportW / 2f).coerceIn(0f, (state.worldWidth - viewportW).coerceAtLeast(0f))
    val camY = (state.playerY - viewportH / 2f).coerceIn(0f, (state.worldHeight - viewportH).coerceAtLeast(0f))
    return Offset(camX, camY)
}

fun DrawScope.drawOpenWorldSandbox(
    state: SandboxWorldState,
    dayParkBitmap: ImageBitmap,
    duskPlazaBitmap: ImageBitmap,
    textMeasurer: TextMeasurer
) {
    val vw = size.width
    val vh = size.height
    val cam = computeCameraOrigin(state, vw, vh)

    // 1. Unified Seamless Realistic Park & Plaza World (Single vertical horizon, horizontally mirrored for zero seams)
    val worldBitmap = when (state.timeOfDay) {
        WorldTimeOfDay.DAY_PARK -> dayParkBitmap
        WorldTimeOfDay.DUSK_PLAZA -> duskPlazaBitmap
    }
    val halfW = state.worldWidth * 0.5f
    val worldTopScreen = (-cam.y).roundToInt()
    val worldHeightPx = state.worldHeight.roundToInt().coerceAtLeast(vh.roundToInt())

    // Left half [0 .. halfW]
    val leftScreenX = (-cam.x).roundToInt()
    if (leftScreenX + halfW > 0f && leftScreenX < vw) {
        drawImage(
            image = worldBitmap,
            dstOffset = IntOffset(leftScreenX, worldTopScreen),
            dstSize = IntSize(halfW.roundToInt() + 2, worldHeightPx + 2)
        )
    }

    // Right half [halfW .. worldWidth] seamlessly mirrored at x = halfW so left/right edges match identically
    val seamScreenX = halfW - cam.x
    if (seamScreenX < vw && seamScreenX + halfW > 0f) {
        withTransform({
            scale(scaleX = -1f, scaleY = 1f, pivot = Offset(seamScreenX, 0f))
        }) {
            drawImage(
                image = worldBitmap,
                dstOffset = IntOffset((seamScreenX - halfW).roundToInt(), worldTopScreen),
                dstSize = IntSize(halfW.roundToInt() + 2, worldHeightPx + 2)
            )
        }
    }

    // Subtle atmospheric contrast vignette so cartoon enemies & blood splashes read clearly
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0x200B1120),
                Color.Transparent,
                Color(0x320B1120)
            )
        ),
        size = size
    )

    // Subtle stone curb indicating walkable plaza ground boundary
    val groundBoundaryY = state.walkableMinY - cam.y - 18f
    if (groundBoundaryY in -10f..(vh + 10f)) {
        drawLine(
            color = Color(0x55E2E8F0),
            start = Offset(0f, groundBoundaryY),
            end = Offset(vw, groundBoundaryY),
            strokeWidth = 2.dp.toPx()
        )
    }

    // 2. Ground blood splatters across open world
    for (decal in state.groundDecals) {
        val sx = decal.x - cam.x
        val sy = decal.y - cam.y
        if (sx < -80f || sx > vw + 80f || sy < -80f || sy > vh + 80f) continue
        val alpha = (decal.life / decal.maxLife).coerceIn(0f, 1f) * 0.78f
        val rx = decal.radius * decal.stretchX
        val ry = decal.radius * 0.48f
        drawOval(
            color = Color(0xFF7F1D1D).copy(alpha = alpha),
            topLeft = Offset(sx - rx, sy - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        drawOval(
            color = Color(0xFFDC2626).copy(alpha = alpha * 0.7f),
            topLeft = Offset(sx - rx * 0.55f, sy - ry * 0.55f),
            size = Size(rx * 1.1f, ry * 1.1f)
        )
    }

    // 3. World Props (benches, lamps, crates, fountain pillar)
    for (prop in state.props) {
        val sx = prop.x - cam.x
        val sy = prop.y - cam.y
        if (sx < -120f || sx > vw + 120f || sy < -120f || sy > vh + 120f) continue
        drawWorldProp(prop.kind, sx, sy)
    }

    // 4. Live Ticking Bombs
    for (bomb in state.bombs) {
        val sx = bomb.x - cam.x
        val sy = bomb.y - cam.y
        val pulse = (sin(bomb.fuseRemaining * 22f) + 1f) * 0.5f
        drawCircle(
            color = Color(0xFFEF4444).copy(alpha = 0.16f + pulse * 0.15f),
            radius = bomb.blastRadius,
            center = Offset(sx, sy)
        )
        drawCircle(
            color = Color(0xFFEF4444).copy(alpha = 0.65f),
            radius = bomb.blastRadius,
            center = Offset(sx, sy),
            style = Stroke(2.dp.toPx())
        )
        drawCircle(Color(0xFF1E293B), 16.dp.toPx(), Offset(sx, sy))
        drawCircle(if (pulse > 0.5f) Color(0xFFEF4444) else Color(0xFFFACC15), 7.dp.toPx(), Offset(sx, sy))
    }

    // 5. Depth-sorted entities (Local Hero + Co-Op Teammates + Windows BFDI + Stickmen)
    val sortedEnemies = state.enemies.sortedBy { it.y }
    val sortedRemotes = state.remotePlayers.sortedBy { it.y }
    var remoteIdx = 0
    var playerDrawn = false

    for (enemy in sortedEnemies) {
        while (remoteIdx < sortedRemotes.size && sortedRemotes[remoteIdx].y <= enemy.y) {
            val rp = sortedRemotes[remoteIdx++]
            if (!playerDrawn && state.playerY <= rp.y) {
                drawSandboxHero(state, cam)
                playerDrawn = true
            }
            drawRemoteTeammate(rp, cam, textMeasurer)
        }
        if (!playerDrawn && state.playerY <= enemy.y) {
            drawSandboxHero(state, cam)
            playerDrawn = true
        }
        val sx = enemy.x - cam.x
        val sy = enemy.y - cam.y
        if (sx < -140f || sx > vw + 140f || sy < -140f || sy > vh + 140f) continue

        val unitRadius = 28.dp.toPx() * enemy.type.scaleFactor
        val alpha = if (enemy.isDying) (enemy.deathTimer / 0.42f).coerceIn(0f, 1f) else 1f

        // Gravity Fling tether line if grabbed
        if (enemy.isGrabbed) {
            drawLine(
                color = Color(0xFF38BDF8),
                start = Offset(state.playerX - cam.x, state.playerY - cam.y - 10f),
                end = Offset(sx, sy),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Contact shadow
        drawOval(
            color = Color.Black.copy(alpha = 0.38f * alpha),
            topLeft = Offset(sx - unitRadius * 0.85f, sy + unitRadius * 0.92f),
            size = Size(unitRadius * 1.7f, unitRadius * 0.34f)
        )

        when (enemy.type) {
            EnemyType.STICKMAN -> drawStickmanFighter(enemy, sx, sy, unitRadius, alpha)
            EnemyType.WIN_95 -> drawWin95Bfdi(enemy, sx, sy, unitRadius, alpha)
            EnemyType.WIN_XP -> drawWinXpBfdi(enemy, sx, sy, unitRadius, alpha)
            EnemyType.WIN_7 -> drawWin7Bfdi(enemy, sx, sy, unitRadius, alpha)
            EnemyType.WIN_11 -> drawWin11Bfdi(enemy, sx, sy, unitRadius, alpha)
            EnemyType.BSOD_BOSS -> drawBsodBossBfdi(enemy, sx, sy, unitRadius, alpha)
        }
    }
    while (remoteIdx < sortedRemotes.size) {
        val rp = sortedRemotes[remoteIdx++]
        if (!playerDrawn && state.playerY <= rp.y) {
            drawSandboxHero(state, cam)
            playerDrawn = true
        }
        drawRemoteTeammate(rp, cam, textMeasurer)
    }
    if (!playerDrawn) {
        drawSandboxHero(state, cam)
    }

    // 6. Melee slash & hammer shockwave effects
    for (slash in state.slashEffects) {
        val sx = slash.x - cam.x
        val sy = slash.y - cam.y
        val alpha = (slash.life / slash.maxLife).coerceIn(0f, 1f)
        val effectColor = when (slash.weapon) {
            WeaponType.DUAL_SMG -> Color(0xFFEF4444)
            WeaponType.RAIL_RIFLE -> Color(0xFFFACC15)
            WeaponType.BLAST_LAUNCHER -> Color(0xFFF97316)
            else -> Color(0xFF38BDF8)
        }
        if (slash.arcDegrees >= 359f) {
            val expand = 1f + (1f - alpha) * 0.22f
            drawCircle(
                color = effectColor.copy(alpha = alpha * 0.45f),
                radius = slash.radius * expand,
                center = Offset(sx, sy)
            )
            drawCircle(
                color = effectColor.copy(alpha = alpha),
                radius = slash.radius * expand,
                center = Offset(sx, sy),
                style = Stroke(5.dp.toPx())
            )
        } else {
            val startDeg = (slash.angleRad * 180f / PI.toFloat()) - slash.arcDegrees * 0.5f
            drawArc(
                color = effectColor.copy(alpha = alpha * 0.78f),
                startAngle = startDeg,
                sweepAngle = slash.arcDegrees,
                useCenter = true,
                topLeft = Offset(sx - slash.radius, sy - slash.radius),
                size = Size(slash.radius * 2f, slash.radius * 2f)
            )
        }
    }

    // 7. Flying crimson blood droplets
    for (p in state.bloodParticles) {
        val sx = p.x - cam.x
        val sy = p.y - cam.y
        if (sx < -40f || sx > vw + 40f || sy < -40f || sy > vh + 40f) continue
        val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
        val color = if (p.isDarkDrop) Color(0xFF991B1B) else Color(0xFFEF4444)
        drawCircle(color.copy(alpha = alpha), p.radius, Offset(sx, sy))
    }

    // 8. Floating Health Status Popups above injured enemies
    for (enemy in sortedEnemies) {
        if (enemy.currentHp < enemy.maxHp || enemy.statusPopupTimer > 0f) {
            val sx = enemy.x - cam.x
            val sy = enemy.y - cam.y
            if (sx < -120f || sx > vw + 120f || sy < -120f || sy > vh + 120f) continue
            val unitRadius = 28.dp.toPx() * enemy.type.scaleFactor
            drawEnemyHealthStatusPopup(
                enemy = enemy,
                cx = sx.coerceIn(70.dp.toPx(), vw - 70.dp.toPx()),
                topY = (sy - unitRadius * 1.48f).coerceAtLeast(56.dp.toPx()),
                textMeasurer = textMeasurer
            )
        }
    }

    // 9. Floating damage numbers
    for (dtText in state.damageTexts) {
        val sx = dtText.x - cam.x
        val sy = dtText.y - cam.y
        if (sx < -60f || sx > vw + 60f || sy < -60f || sy > vh + 60f) continue
        val alpha = (dtText.life / dtText.maxLife).coerceIn(0f, 1f)
        val layout = textMeasurer.measure(
            text = dtText.text,
            style = TextStyle(
                color = if (dtText.isCritical) Color(0xFFFACC15) else Color(0xFFFF6B6B),
                fontSize = if (dtText.isCritical) 15.sp else 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        drawText(
            textLayoutResult = layout,
            topLeft = Offset((sx - layout.size.width / 2f).coerceIn(8f, vw - layout.size.width - 8f), sy.coerceAtLeast(24f)),
            alpha = alpha
        )
    }
}

private fun DrawScope.drawRemoteTeammate(
    rp: RemotePlayerSnapshot,
    cam: Offset,
    textMeasurer: TextMeasurer
) {
    val sx = rp.x - cam.x
    val sy = rp.y - cam.y
    if (sx < -120f || sx > size.width + 120f || sy < -120f || sy > size.height + 120f) return

    val r = 26.dp.toPx()
    val stride = sin(rp.animPhase) * r * 0.36f
    val strokeW = r * 0.18f
    val rimColor = Color(0xFF10B981)
    val bodyColor = Color(0xFF064E3B)

    // Shadow & co-op ground ring
    drawOval(
        color = Color.Black.copy(alpha = 0.38f),
        topLeft = Offset(sx - r * 0.85f, sy + r * 0.90f),
        size = Size(r * 1.7f, r * 0.34f)
    )
    drawOval(
        color = rimColor.copy(alpha = 0.45f),
        topLeft = Offset(sx - r * 0.95f, sy + r * 0.82f),
        size = Size(r * 1.9f, r * 0.44f),
        style = Stroke(2.dp.toPx())
    )

    val hip = Offset(sx, sy + r * 0.32f)
    drawLine(rimColor, hip, Offset(sx - stride, sy + r * 0.98f), strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(bodyColor, hip, Offset(sx - stride, sy + r * 0.98f), strokeW, StrokeCap.Round)
    drawLine(rimColor, hip, Offset(sx + stride, sy + r * 0.98f), strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(bodyColor, hip, Offset(sx + stride, sy + r * 0.98f), strokeW, StrokeCap.Round)

    val shoulder = Offset(sx, sy - r * 0.28f)
    drawLine(rimColor, shoulder, hip, strokeW + 3.dp.toPx(), StrokeCap.Round)
    drawLine(bodyColor, shoulder, hip, strokeW, StrokeCap.Round)

    val fx = cos(rp.facingAngle)
    val fy = sin(rp.facingAngle)
    val hand = Offset(sx + fx * r * 0.85f, sy - r * 0.1f + fy * r * 0.70f)
    drawLine(bodyColor, shoulder, hand, strokeW * 0.9f, StrokeCap.Round)
    drawCircle(Color(0xFFFACC15), 6.dp.toPx(), hand)

    val headCenter = Offset(sx, sy - r * 0.58f)
    drawCircle(rimColor, r * 0.34f, headCenter)
    drawCircle(bodyColor, r * 0.30f, headCenter)
    drawRoundRect(
        color = Color(0xFF34D399),
        topLeft = Offset(headCenter.x + fx * r * 0.05f - r * 0.16f, headCenter.y - r * 0.08f),
        size = Size(r * 0.34f, r * 0.12f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )

    // Floating Teammate Nameplate
    val tag = "${rp.name} • ${rp.sessionKills}K"
    val layout = textMeasurer.measure(
        text = tag,
        style = TextStyle(color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    )
    val badgeW = layout.size.width + 14.dp.toPx()
    val badgeH = layout.size.height + 6.dp.toPx()
    val badgeLeft = sx - badgeW / 2f
    val badgeTop = sy - r * 1.48f - badgeH
    drawRoundRect(Color(0xDD06281E), Offset(badgeLeft, badgeTop), Size(badgeW, badgeH), CornerRadius(6.dp.toPx(), 6.dp.toPx()))
    drawRoundRect(rimColor.copy(alpha = 0.8f), Offset(badgeLeft, badgeTop), Size(badgeW, badgeH), CornerRadius(6.dp.toPx(), 6.dp.toPx()), style = Stroke(1.2.dp.toPx()))
    drawText(layout, topLeft = Offset(badgeLeft + 7.dp.toPx(), badgeTop + 3.dp.toPx()))
}

private fun DrawScope.drawSandboxHero(state: SandboxWorldState, cam: Offset) {
    val sx = state.playerX - cam.x
    val sy = state.playerY - cam.y
    val r = 27.dp.toPx()
    val stride = sin(state.playerAnimPhase) * r * 0.42f
    val strokeW = r * 0.19f

    // Shadow & dash aura
    drawOval(
        color = Color.Black.copy(alpha = 0.42f),
        topLeft = Offset(sx - r * 0.85f, sy + r * 0.90f),
        size = Size(r * 1.7f, r * 0.34f)
    )
    if (state.dashActiveTimer > 0f) {
        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.35f), r * 1.25f, Offset(sx, sy))
    }

    val heroColor = Color(0xFF0F172A)
    val rimColor = Color(0xFF38BDF8)

    // Legs
    val hip = Offset(sx, sy + r * 0.32f)
    drawLine(rimColor, hip, Offset(sx - stride, sy + r * 0.98f), strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(heroColor, hip, Offset(sx - stride, sy + r * 0.98f), strokeW, StrokeCap.Round)
    drawLine(rimColor, hip, Offset(sx + stride, sy + r * 0.98f), strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(heroColor, hip, Offset(sx + stride, sy + r * 0.98f), strokeW, StrokeCap.Round)

    // Torso
    val shoulder = Offset(sx, sy - r * 0.28f)
    drawLine(rimColor, shoulder, hip, strokeW + 3.dp.toPx(), StrokeCap.Round)
    drawLine(heroColor, shoulder, hip, strokeW, StrokeCap.Round)

    // Facing weapon arm
    val fx = cos(state.playerFacingAngle)
    val fy = sin(state.playerFacingAngle)
    val hand = Offset(sx + fx * r * 0.88f, sy - r * 0.1f + fy * r * 0.72f)
    drawLine(heroColor, shoulder, hand, strokeW * 0.9f, StrokeCap.Round)

    // Equipped sandbox tool visual
    when (state.equippedTool) {
        WeaponType.DUAL_SMG -> {
            val tip = Offset(hand.x + fx * r * 0.95f, hand.y + fy * r * 0.95f)
            drawLine(Color(0xFFE2E8F0), hand, tip, 4.dp.toPx(), StrokeCap.Round)
        }
        WeaponType.RAIL_RIFLE -> {
            val head = Offset(hand.x + fx * r * 0.65f, hand.y + fy * r * 0.65f)
            drawLine(Color(0xFF94A3B8), hand, head, 4.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFFACC15), 9.dp.toPx(), head)
        }
        WeaponType.SHOTGUN -> drawCircle(Color(0xFF38BDF8), 7.dp.toPx(), hand)
        WeaponType.BLAST_LAUNCHER -> drawCircle(Color(0xFFEF4444), 7.dp.toPx(), hand)
        else -> drawCircle(Color(0xFF38BDF8), 6.dp.toPx(), hand)
    }

    // Head + Glowing Cyan Visor
    val headCenter = Offset(sx, sy - r * 0.58f)
    drawCircle(rimColor, r * 0.34f, headCenter)
    drawCircle(heroColor, r * 0.30f, headCenter)
    drawRoundRect(
        color = Color(0xFF38BDF8),
        topLeft = Offset(headCenter.x + fx * r * 0.05f - r * 0.16f, headCenter.y - r * 0.08f),
        size = Size(r * 0.34f, r * 0.12f),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
}

private fun DrawScope.drawWorldProp(kind: PropKind, sx: Float, sy: Float) {
    when (kind) {
        PropKind.BENCH -> {
            drawOval(Color.Black.copy(alpha = 0.25f), Offset(sx - 38f, sy + 12f), Size(76f, 18f))
            drawRoundRect(Color(0xFF78350F), Offset(sx - 34f, sy - 10f), Size(68f, 22f), CornerRadius(5f, 5f))
            drawRect(Color(0xFF451A03), Offset(sx - 34f, sy - 16f), Size(68f, 7f))
        }
        PropKind.CRATE -> {
            drawOval(Color.Black.copy(alpha = 0.28f), Offset(sx - 24f, sy + 16f), Size(48f, 14f))
            drawRect(Color(0xFFB45309), Offset(sx - 20f, sy - 20f), Size(40f, 40f))
            drawRect(Color(0xFF451A03), Offset(sx - 20f, sy - 20f), Size(40f, 40f), style = Stroke(2.5.dp.toPx()))
            drawLine(Color(0xFF451A03), Offset(sx - 20f, sy - 20f), Offset(sx + 20f, sy + 20f), 2.dp.toPx())
        }
        PropKind.LAMP -> {
            drawCircle(Color(0xFFFDE047).copy(alpha = 0.18f), 48f, Offset(sx, sy - 58f))
            drawLine(Color(0xFF1E293B), Offset(sx, sy), Offset(sx, sy - 58f), 5.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFFEF08A), 9.dp.toPx(), Offset(sx, sy - 58f))
        }
        PropKind.FOUNTAIN_PILLAR -> {
            drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), 78f, Offset(sx, sy))
            drawCircle(Color(0xFF94A3B8), 64f, Offset(sx, sy), style = Stroke(8.dp.toPx()))
            drawCircle(Color(0xFF64748B), 24f, Offset(sx, sy))
        }
    }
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

    val hip = Offset(cx + hitTilt * 0.4f, cy + r * 0.35f)
    drawLine(bodyColor.copy(alpha = alpha), hip, Offset(cx - stride, cy + r * 0.98f), strokeW, StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), hip, Offset(cx + stride, cy + r * 0.98f), strokeW, StrokeCap.Round)

    val shoulder = Offset(cx + hitTilt, cy - r * 0.28f)
    drawLine(outlineGlow, shoulder, hip, strokeW + 2.dp.toPx(), StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), shoulder, hip, strokeW, StrokeCap.Round)

    val armWave = sin(enemy.animPhase * 1.4f) * r * 0.25f
    drawLine(bodyColor.copy(alpha = alpha), shoulder, Offset(cx - r * 0.52f, cy + armWave), strokeW * 0.85f, StrokeCap.Round)
    drawLine(bodyColor.copy(alpha = alpha), shoulder, Offset(cx + r * 0.45f, cy - armWave * 0.5f), strokeW * 0.85f, StrokeCap.Round)

    val headCenter = Offset(cx + hitTilt * 1.2f, cy - r * 0.58f)
    drawCircle(outlineGlow, r * 0.33f, headCenter)
    drawCircle(bodyColor.copy(alpha = alpha), r * 0.30f, headCenter)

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
    val frameFill = if (enemy.hitFlashTimer > 0f) Color(0xFFFCA5A5) else Color(0xFFD4D0C8)
    drawRect(frameFill.copy(alpha = alpha), topLeft, Size(boxW, boxH))
    drawRect(Color.Black.copy(alpha = alpha), topLeft, Size(boxW, boxH), style = Stroke(2.2.dp.toPx()))
    val titleH = boxH * 0.22f
    drawRect(Color(0xFF000080).copy(alpha = alpha), Offset(topLeft.x + 3f, topLeft.y + 3f), Size(boxW - 6f, titleH))
    val badgeSize = titleH * 0.65f
    drawFourPaneGrid(topLeft.x + 6f, topLeft.y + (titleH - badgeSize) / 2f + 2f, badgeSize, alpha, Color(0xFFE11D48), Color(0xFF16A34A), Color(0xFF0284C7), Color(0xFFEAB308))
    val emblemS = boxW * 0.44f
    drawFourPaneGrid(cx - emblemS / 2f, topLeft.y + titleH + boxH * 0.10f, emblemS, alpha * 0.85f, Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFFACC15))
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
    val bodyFill = if (enemy.hitFlashTimer > 0f) Color(0xFFFCA5A5) else Color(0xFFECE9D8)
    drawRoundRect(bodyFill.copy(alpha = alpha), topLeft, Size(boxW, boxH), corner)
    drawRoundRect(Color(0xFF0054E3).copy(alpha = alpha), topLeft, Size(boxW, boxH * 0.25f), corner)
    drawRect(Color(0xFF3C9D30).copy(alpha = alpha), Offset(topLeft.x + 2f, topLeft.y + boxH - boxH * 0.14f), Size(boxW * 0.42f, boxH * 0.13f))
    drawRoundRect(Color(0xFF003C9E).copy(alpha = alpha), topLeft, Size(boxW, boxH), corner, style = Stroke(2.4.dp.toPx()))
    val emblemS = boxW * 0.48f
    drawFourPaneGrid(cx - emblemS / 2f, topLeft.y + boxH * 0.30f, emblemS, alpha * 0.9f, Color(0xFFF04E23), Color(0xFF7FBA00), Color(0xFF00A4EF), Color(0xFFFFB900))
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
    val sheenPath = Path().apply {
        moveTo(topLeft.x + boxW * 0.08f, topLeft.y)
        lineTo(topLeft.x + boxW * 0.55f, topLeft.y)
        lineTo(topLeft.x + boxW * 0.22f, topLeft.y + boxH * 0.58f)
        lineTo(topLeft.x, topLeft.y + boxH * 0.35f)
        close()
    }
    drawPath(sheenPath, Color.White.copy(alpha = 0.35f * alpha))
    drawRoundRect(Color(0xFF0369A1).copy(alpha = alpha), topLeft, Size(boxW, boxH), corner, style = Stroke(2.4.dp.toPx()))
    val emblemS = boxW * 0.46f
    drawCircle(Color.White.copy(alpha = 0.35f * alpha), emblemS * 0.64f, Offset(cx, topLeft.y + boxH * 0.50f))
    drawFourPaneGrid(cx - emblemS / 2f, topLeft.y + boxH * 0.26f, emblemS, alpha * 0.92f, Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF0EA5E9), Color(0xFFFACC15))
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
    val lineColor = Color(0xFFE0F2FE).copy(alpha = 0.72f * alpha)
    drawLine(lineColor, Offset(cx, topLeft.y + 4f), Offset(cx, topLeft.y + boxH - 4f), 2.6.dp.toPx())
    drawLine(lineColor, Offset(topLeft.x + 4f, topLeft.y + boxH * 0.5f), Offset(topLeft.x + boxW - 4f, topLeft.y + boxH * 0.5f), 2.6.dp.toPx())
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
    val bodyColor = if (enemy.hitFlashTimer > 0f) Color(0xFFDC2626) else Color(0xFF1D4ED8)
    drawRoundRect(bodyColor.copy(alpha = alpha), topLeft, Size(boxW, boxH), CornerRadius(r * 0.14f, r * 0.14f))
    drawRect(Color(0xFF991B1B).copy(alpha = alpha), topLeft, Size(boxW, boxH * 0.22f))
    drawRoundRect(Color(0xFFF8FAFC).copy(alpha = alpha), topLeft, Size(boxW, boxH), CornerRadius(r * 0.14f, r * 0.14f), style = Stroke(3.dp.toPx()))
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

    drawLine(limbColor.copy(alpha = alpha), Offset(cx - r * 0.28f, cy + r * 0.42f), Offset(cx - r * 0.34f - stride, cy + r * 0.98f), limbW, StrokeCap.Round)
    drawLine(limbColor.copy(alpha = alpha), Offset(cx + r * 0.28f, cy + r * 0.42f), Offset(cx + r * 0.34f + stride, cy + r * 0.98f), limbW, StrokeCap.Round)
    drawCircle(limbColor.copy(alpha = alpha), limbW * 0.85f, Offset(cx - r * 0.34f - stride, cy + r * 0.98f))
    drawCircle(limbColor.copy(alpha = alpha), limbW * 0.85f, Offset(cx + r * 0.34f + stride, cy + r * 0.98f))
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
        val eyeRx = faceScale * 0.20f
        val eyeRy = faceScale * 0.27f
        for (sign in listOf(-1f, 1f)) {
            val ex = cx + sign * eyeOffsetX
            drawOval(Color.White.copy(alpha = alpha), Offset(ex - eyeRx, eyeY - eyeRy), Size(eyeRx * 2f, eyeRy * 2f))
            drawOval(Color.Black.copy(alpha = alpha), Offset(ex - eyeRx, eyeY - eyeRy), Size(eyeRx * 2f, eyeRy * 2f), style = Stroke(1.8.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = alpha), eyeRx * 0.48f, Offset(ex - eyeRx * 0.15f, eyeY))
        }
        if (enemy.currentHp < enemy.maxHp || isBoss) {
            drawLine(Color.Black.copy(alpha = alpha), Offset(cx - eyeOffsetX - eyeRx, eyeY - eyeRy * 1.15f), Offset(cx - eyeOffsetX + eyeRx * 0.8f, eyeY - eyeRy * 0.72f), 2.2.dp.toPx(), StrokeCap.Round)
            drawLine(Color.Black.copy(alpha = alpha), Offset(cx + eyeOffsetX + eyeRx, eyeY - eyeRy * 1.15f), Offset(cx + eyeOffsetX - eyeRx * 0.8f, eyeY - eyeRy * 0.72f), 2.2.dp.toPx(), StrokeCap.Round)
        }
    }

    val mouthY = cy + faceScale * 0.28f
    val mouthW = faceScale * 0.56f
    if (enemy.currentHp < enemy.maxHp || enemy.hitFlashTimer > 0f) {
        drawRoundRect(
            color = Color(0xFF1E0808).copy(alpha = alpha),
            topLeft = Offset(cx - mouthW * 0.5f, mouthY - faceScale * 0.14f),
            size = Size(mouthW, faceScale * 0.30f),
            cornerRadius = CornerRadius(faceScale * 0.12f, faceScale * 0.12f)
        )
        drawRect(Color.White.copy(alpha = alpha), Offset(cx - mouthW * 0.38f, mouthY - faceScale * 0.12f), Size(mouthW * 0.76f, faceScale * 0.09f))
    } else {
        val smile = Path().apply {
            moveTo(cx - mouthW * 0.45f, mouthY - faceScale * 0.05f)
            quadraticTo(cx, mouthY + faceScale * 0.26f, cx + mouthW * 0.45f, mouthY - faceScale * 0.05f)
        }
        drawPath(smile, Color.Black.copy(alpha = alpha), style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawXEyes(center: Offset, size: Float, color: Color, spread: Float = size * 1.25f) {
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

private fun DrawScope.drawEnemyBloodMarks(enemy: ActiveEnemy, cx: Float, cy: Float, spread: Float, alpha: Float) {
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
        drawLine(Color(0xFF991B1B).copy(alpha = 0.82f * alpha), pos, Offset(pos.x, pos.y + spread * 0.24f), 2.dp.toPx(), StrokeCap.Round)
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
        style = TextStyle(color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    )
    val hpLayout = textMeasurer.measure(
        text = hpText,
        style = TextStyle(color = Color(0xFFF8FAFC), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    )

    val cardW = maxOf(headerLayout.size.width, hpLayout.size.width).toFloat() + 18.dp.toPx()
    val cardH = 34.dp.toPx()
    val cardLeft = cx - cardW / 2f
    val cardTop = topY - cardH

    drawRoundRect(Color(0xEB0F172A), Offset(cardLeft, cardTop), Size(cardW, cardH), CornerRadius(7.dp.toPx(), 7.dp.toPx()))
    drawRoundRect(statusColor.copy(alpha = 0.9f), Offset(cardLeft, cardTop), Size(cardW, cardH), CornerRadius(7.dp.toPx(), 7.dp.toPx()), style = Stroke(1.3.dp.toPx()))
    drawText(headerLayout, topLeft = Offset(cardLeft + 9.dp.toPx(), cardTop + 3.dp.toPx()))

    val barLeft = cardLeft + 9.dp.toPx()
    val barTop = cardTop + 17.dp.toPx()
    val barW = cardW - 18.dp.toPx()
    val barH = 4.5.dp.toPx()
    drawRoundRect(Color(0xFF334155), Offset(barLeft, barTop), Size(barW, barH), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
    if (enemy.hpFraction > 0f) {
        drawRoundRect(statusColor, Offset(barLeft, barTop), Size(barW * enemy.hpFraction, barH), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
    }
    drawText(hpLayout, topLeft = Offset(barLeft, barTop + 5.dp.toPx()))
}
