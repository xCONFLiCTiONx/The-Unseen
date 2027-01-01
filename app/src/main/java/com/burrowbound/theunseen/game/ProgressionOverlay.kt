package com.burrowbound.theunseen.game

import android.graphics.*
import kotlin.math.*

/**
 * Clean atmospheric canvas overlays for:
 * - SPECIMEN REGISTRY UPDATED popup card (non-blocking in-game release card!)
 * - Milestone Trophy unlocked banner (Bronze / Silver / Gold / Platinum)
 * - Full 50-specimen paginated REGISTRY browser + individual dossier viewer
 * - PERSONAL STATS & TROPHIES dashboard (3 core pillars + neutralization breakdown + 7 trophies)
 * - GAME JOLT Account, Scoreboard, Trophy & Cloud Save status panel
 * - Enhanced Chapter Complete debrief card
 */
class ProgressionOverlay(private val monoType: Typeface) {

    // Interactive hitboxes updated each frame so touch & gamepad stay 100% aligned
    val registrySlotRects = Array(10) { RectF() }
    var regPrevRect = RectF()
    var regNextRect = RectF()
    var regBackRect = RectF()

    var statsBackRect = RectF()
    var statsGjRect = RectF()

    var gjSignInRect = RectF()
    var gjSyncRect = RectF()
    var gjSignOutRect = RectF()
    var gjBackRect = RectF()

    var completeMenuRect = RectF()
    var completeRegRect = RectF()

    fun drawInGameBanners(c: Canvas, w: Float, h: Float, prog: ProgressionManager) {
        val unit = min(w, h)
        // 1. SPECIMEN REGISTRY UPDATED Card (slides cleanly from bottom-center-top so touch controls stay unobstructed!)
        prog.activeRegistryBanner?.let { b ->
            val inFrac = (b.age / 0.35f).coerceIn(0f, 1f)
            val outFrac = ((b.maxAge - b.age) / 0.45f).coerceIn(0f, 1f)
            val alpha = min(inFrac, outFrac)
            val slideY = (1f - inFrac) * (-unit * 0.06f)

            val cardW = min(w * 0.52f, 940f)
            val cardH = unit * 0.168f
            val left = (w - cardW) * 0.5f + unit * 0.04f
            val top = unit * 0.088f + slideY
            val r = RectF(left, top, left + cardW, top + cardH)

            val ar = (b.specimen.accentR * 255).toInt().coerceIn(0, 255)
            val ag = (b.specimen.accentG * 255).toInt().coerceIn(0, 255)
            val ab = (b.specimen.accentB * 255).toInt().coerceIn(0, 255)
            val a255 = (alpha * 242).toInt().coerceIn(0, 255)

            c.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 234).toInt(), 8, 14, 20)
            })
            c.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 228).toInt(), ar, ag, ab)
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
            })
            // Left specimen glow emblem
            val badgeCx = left + cardH * 0.46f
            val badgeCy = r.centerY()
            val badgeR = cardH * 0.28f
            c.drawCircle(badgeCx, badgeCy, badgeR * 1.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 48).toInt(), ar, ag, ab)
            })
            c.drawCircle(badgeCx, badgeCy, badgeR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 215).toInt(), ar, ag, ab)
                style = Paint.Style.STROKE; strokeWidth = 2.6f
            })
            c.drawCircle(badgeCx, badgeCy, badgeR * 0.46f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 230).toInt(), ar, ag, ab)
            })

            val tx = left + cardH * 0.90f
            val maxTxtW = (r.right - 26f) - tx
            fun drawFit(text: String, y: Float, paint: Paint) {
                val mw = paint.measureText(text)
                if (mw > maxTxtW && mw > 1f) paint.textSize *= (maxTxtW / mw)
                c.drawText(text, tx, y, paint)
            }

            val hdr = if (b.isReEncounter) "SPECIMEN RE-ENCOUNTERED" else "SPECIMEN REGISTRY UPDATED"
            drawFit(hdr, top + cardH * 0.25f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(a255, ar, ag, ab)
                typeface = monoType; textSize = cardH * 0.135f; letterSpacing = 0.12f
            })
            val numStr = b.specimen.number.toString().padStart(2, '0')
            val statusSub = if (b.isReEncounter) "ALLY SIGNAL DETECTED" else "SPECIMEN RELEASED"
            drawFit("$numStr / ${b.totalCount}  ·  $statusSub", top + cardH * 0.49f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(a255, 238, 246, 250)
                typeface = monoType; textSize = cardH * 0.168f; letterSpacing = 0.05f
            })
            drawFit("${b.specimen.id} · ${b.specimen.codename}  (${b.specimen.classification})", top + cardH * 0.69f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 214).toInt(), 176, 206, 218)
                textSize = cardH * 0.118f
            })
            val rem = (b.totalCount - b.rescuedCount).coerceAtLeast(0)
            val footer = if (b.isReEncounter) "Status: FREE · RETURNED IN PERIMETER FOREST" else "Status: RELEASED   |   Rescued: ${b.rescuedCount}   Remaining: $rem"
            drawFit(footer, top + cardH * 0.87f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 232).toInt(), 132, 238, 194)
                typeface = monoType; textSize = cardH * 0.110f; letterSpacing = 0.04f
            })
        }

        // 2. Milestone Trophy Unlocked Toast (subtle top-left strip so it never collides with Pause or Registry card)
        prog.activeTrophyBanner?.let { tb ->
            val inFrac = (tb.age / 0.30f).coerceIn(0f, 1f)
            val outFrac = ((tb.maxAge - tb.age) / 0.45f).coerceIn(0f, 1f)
            val alpha = min(inFrac, outFrac)
            val tw = min(w * 0.24f, 390f)
            val th = unit * 0.105f
            val tx = unit * 0.032f
            val ty = unit * 0.032f + (1f - inFrac) * (-24f)
            val r = RectF(tx, ty, tx + tw, ty + th)
            val tc = tb.trophy.tier.colorHex
            val tr = Color.red(tc); val tg = Color.green(tc); val tbCol = Color.blue(tc)

            c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 226).toInt(), 10, 14, 18)
            })
            c.drawRoundRect(r, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 235).toInt(), tr, tg, tbCol)
                style = Paint.Style.STROKE; strokeWidth = 2.4f
            })
            c.drawCircle(tx + th * 0.48f, r.centerY(), th * 0.24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 235).toInt(), tr, tg, tbCol)
            })
            val lx = tx + th * 0.88f
            c.drawText("TROPHY · ${tb.trophy.tier.label}", lx, ty + th * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 240).toInt(), tr, tg, tbCol)
                typeface = monoType; textSize = th * 0.18f; letterSpacing = 0.14f
            })
            c.drawText(tb.trophy.title.uppercase(), lx, ty + th * 0.62f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 245).toInt(), 240, 246, 250)
                typeface = monoType; textSize = th * 0.24f; letterSpacing = 0.06f
            })
            c.drawText(tb.trophy.description, lx, ty + th * 0.85f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((alpha * 200).toInt(), 178, 198, 210)
                textSize = th * 0.16f
            })
        }
    }

    fun drawRegistryScreen(
        c: Canvas, w: Float, h: Float,
        prog: ProgressionManager,
        page: Int,
        selectedIdxInPage: Int
    ) {
        c.drawColor(Color.argb(232, 6, 10, 14))
        val pad = min(w, h) * 0.042f

        // Header
        c.drawText("SPECIMEN REGISTRY", pad, h * 0.088f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 240, 246); typeface = monoType; textSize = h * 0.048f; letterSpacing = 0.18f
        })
        val summary = "RESCUED ${prog.rescuedCount} / ${SpecimenCatalog.TOTAL_SPECIMENS}   ·   REMAINING ${prog.remainingCount}   ·   ENCOUNTERED ${prog.encounteredCount}"
        c.drawText(summary, pad, h * 0.132f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(104, 224, 226); typeface = monoType; textSize = h * 0.021f; letterSpacing = 0.10f
        })

        // Left: 2x5 Specimen Grid for current page (10 specimens per page, 5 pages = 50!)
        val gridTop = h * 0.168f
        val gridBottom = h * 0.825f
        val gridLeft = pad
        val gridRight = w * 0.56f
        val cols = 2; val rows = 5
        val gap = h * 0.015f
        val cellW = (gridRight - gridLeft - gap * (cols - 1)) / cols
        val cellH = (gridBottom - gridTop - gap * (rows - 1)) / rows

        val startIdx = page.coerceIn(0, 4) * 10
        for (i in 0 until 10) {
            val col = i % cols
            val row = i / cols
            val l = gridLeft + col * (cellW + gap)
            val t = gridTop + row * (cellH + gap)
            val rect = RectF(l, t, l + cellW, t + cellH)
            registrySlotRects[i] = rect

            val spec = SpecimenCatalog.all[startIdx + i]
            val rescued = spec.id in prog.rescuedIds
            val encountered = spec.id in prog.encounteredIds
            val reSeen = spec.id in prog.reEncounteredIds
            val selected = (i == selectedIdxInPage)

            val ar = (spec.accentR * 255).toInt(); val ag = (spec.accentG * 255).toInt(); val ab = (spec.accentB * 255).toInt()
            c.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    selected -> Color.argb(215, 22, 40, 48)
                    rescued -> Color.argb(175, 12, 26, 30)
                    else -> Color.argb(145, 14, 18, 24)
                }
            })
            c.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    selected -> Color.argb(245, 118, 232, 242)
                    rescued -> Color.argb(200, ar, ag, ab)
                    encountered -> Color.argb(180, 242, 174, 72)
                    else -> Color.argb(95, 76, 92, 106)
                }
                style = Paint.Style.STROKE; strokeWidth = if (selected) 2.8f else 1.5f
            })

            val statusLabel = when {
                reSeen -> "ALLY RETURNED"
                rescued -> "RELEASED"
                encountered -> "CONTAINED"
                spec.chapter > 1 -> "SECTOR ${spec.chapter}"
                else -> "UNDISCOVERED"
            }
            val statusColor = when {
                reSeen -> Color.rgb(122, 248, 208)
                rescued -> Color.rgb(ar, ag, ab)
                encountered -> Color.rgb(245, 178, 78)
                else -> Color.rgb(112, 128, 142)
            }
            val displayName = if (rescued || encountered) spec.codename else if (spec.isSecret) "??? [ANOMALY]" else "CLASSIFIED"

            c.drawText(spec.id, l + 14f, t + cellH * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = statusColor; typeface = monoType; textSize = cellH * 0.24f; letterSpacing = 0.08f
            })
            c.drawText(displayName, l + 14f, t + cellH * 0.66f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (rescued || encountered) Color.rgb(232, 240, 246) else Color.rgb(128, 142, 154)
                textSize = cellH * 0.22f
            })
            c.drawText(statusLabel, rect.right - 12f, t + cellH * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = statusColor; textAlign = Paint.Align.RIGHT; typeface = monoType; textSize = cellH * 0.175f
            })
            if (spec.isSecret) {
                c.drawText("ANOMALY", rect.right - 12f, t + cellH * 0.80f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(190, 232, 168, 255); textAlign = Paint.Align.RIGHT; typeface = monoType; textSize = cellH * 0.155f
                })
            }
        }

        // Right: Selected Specimen Dossier Card
        val dSpec = SpecimenCatalog.all[(startIdx + selectedIdxInPage.coerceIn(0, 9)).coerceIn(0, 49)]
        val dRescued = dSpec.id in prog.rescuedIds
        val dEnc = dSpec.id in prog.encounteredIds
        val dRe = dSpec.id in prog.reEncounteredIds
        val dLeft = gridRight + pad * 0.85f
        val dRect = RectF(dLeft, gridTop, w - pad, gridBottom)
        val dar = (dSpec.accentR * 255).toInt(); val dag = (dSpec.accentG * 255).toInt(); val dab = (dSpec.accentB * 255).toInt()

        c.drawRoundRect(dRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(198, 11, 17, 23)
        })
        c.drawRoundRect(dRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dRescued) Color.argb(215, dar, dag, dab) else Color.argb(120, 92, 112, 128)
            style = Paint.Style.STROKE; strokeWidth = 2.0f
        })

        // Specimen orb silhouette inside dossier chamber
        val orbCx = dRect.centerX()
        val orbCy = dRect.top + dRect.height() * 0.21f
        val orbR = min(dRect.width(), dRect.height()) * 0.14f
        c.drawCircle(orbCx, orbCy, orbR * 1.45f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dRescued || dEnc) Color.argb(38, dar, dag, dab) else Color.argb(24, 90, 108, 122)
        })
        c.drawCircle(orbCx, orbCy, orbR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dRescued) Color.argb(220, dar, dag, dab) else if (dEnc) Color.argb(200, 245, 174, 72) else Color.argb(120, 88, 102, 116)
            style = Paint.Style.STROKE; strokeWidth = 2.6f
        })
        if (dRescued || dEnc) {
            c.drawCircle(orbCx, orbCy, orbR * 0.44f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, dar, dag, dab)
            })
        } else {
            c.drawText("?", orbCx, orbCy + orbR * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(122, 138, 152); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = orbR * 0.95f
            })
        }

        val dx = dRect.left + 26f
        val maxTxtW = dRect.width() - 52f
        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(236, 244, 248); typeface = monoType; textSize = h * 0.032f; letterSpacing = 0.08f
        }
        val keyP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(124, 152, 168); typeface = monoType; textSize = h * 0.017f; letterSpacing = 0.12f
        }
        val valP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 232, 240); textSize = h * 0.022f
        }
        var yCur = dRect.top + dRect.height() * 0.40f
        c.drawText("${dSpec.id}  ·  ${if (dRescued || dEnc) dSpec.codename else "CLASSIFIED"}", dx, yCur, titleP)
        yCur += h * 0.044f

        fun field(label: String, value: String, valueColor: Int = Color.rgb(218, 232, 240)) {
            c.drawText(label, dx, yCur, keyP)
            yCur += h * 0.028f
            valP.color = valueColor
            c.drawText(value, dx, yCur, valP)
            yCur += h * 0.044f
        }

        val stTxt = when {
            dRe -> "RELEASED · RE-ENCOUNTERED IN WILD"
            dRescued -> "RELEASED"
            dEnc -> "CONTAINED (ENCOUNTERED)"
            dSpec.chapter > 1 -> "FUTURE FACILITY SECTOR"
            else -> "CONTAINED (UNDISCOVERED)"
        }
        val stCol = when {
            dRe -> Color.rgb(122, 248, 208)
            dRescued -> Color.rgb(dar, dag, dab)
            dEnc -> Color.rgb(245, 178, 78)
            else -> Color.rgb(154, 168, 180)
        }
        field("CONTAINMENT STATUS", stTxt, stCol)
        field("CLASSIFICATION", if (dRescued || dEnc) dSpec.classification else "Unknown organism")
        field("LOCATION DISCOVERED", dSpec.location)
        field("ENCOUNTER RECORD", when {
            dRe -> "Rescued & encountered again assisting escape"
            dRescued -> "Previously encountered · Released from pod"
            dEnc -> "Chamber sighted · Not yet released"
            else -> "Not yet encountered"
        })
        c.drawText("ARCHIVED FIELD NOTE", dx, yCur, keyP)
        yCur += h * 0.028f
        val loreText = if (dRescued || dEnc) dSpec.lore else "Release or inspect this containment chamber to decrypt facility field notes."
        drawWrappedText(c, loreText, dx, yCur, maxTxtW, h * 0.029f, Paint(valP).apply {
            color = if (dRescued || dEnc) Color.rgb(198, 218, 228) else Color.rgb(124, 138, 150)
            textSize = h * 0.020f
        })

        // Footer Navigation
        val btnH = h * 0.072f
        val btnY = h - pad - btnH
        val navW = w * 0.14f
        regPrevRect = RectF(pad, btnY, pad + navW, btnY + btnH)
        regNextRect = RectF(gridRight - navW, btnY, gridRight, btnY + btnH)
        regBackRect = RectF(w - pad - w * 0.18f, btnY, w - pad, btnY + btnH)

        drawGlassBtn(c, regPrevRect, "< PREV", active = page > 0)
        c.drawText("PAGE ${page + 1} / 5", (regPrevRect.right + regNextRect.left) * 0.5f, regPrevRect.centerY() + h * 0.009f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(176, 206, 218); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.022f; letterSpacing = 0.12f
        })
        drawGlassBtn(c, regNextRect, "NEXT >", active = page < 4)
        drawGlassBtn(c, regBackRect, "BACK", active = true, accent = Color.rgb(118, 218, 228))
    }

    fun drawStatsScreen(c: Canvas, w: Float, h: Float, prog: ProgressionManager, gj: GameJoltClient) {
        c.drawColor(Color.argb(232, 6, 10, 14))
        val pad = min(w, h) * 0.042f

        c.drawText("PERSONAL STATS & TROPHIES", pad, h * 0.088f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 240, 246); typeface = monoType; textSize = h * 0.045f; letterSpacing = 0.16f
        })
        c.drawText("GAME JOLT: ${gj.statusText}", w - pad, h * 0.088f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (gj.isAuthenticated) Color.rgb(104, 238, 194) else Color.rgb(178, 196, 208)
            textAlign = Paint.Align.RIGHT; typeface = monoType; textSize = h * 0.019f; letterSpacing = 0.10f
        })

        // Top 3 Defining Pillar Scoreboard Cards!
        val cardsTop = h * 0.125f
        val cardsH = h * 0.215f
        val gap = w * 0.022f
        val cardW = (w - pad * 2 - gap * 2) / 3f

        drawPillarCard(
            c, RectF(pad, cardsTop, pad + cardW, cardsTop + cardsH),
            "01 · SPECIMENS RESCUED",
            "${prog.rescuedCount} / ${SpecimenCatalog.TOTAL_SPECIMENS}",
            "Remaining: ${prog.remainingCount}  ·  Encountered: ${prog.encounteredCount}",
            Color.rgb(74, 228, 216)
        )
        drawPillarCard(
            c, RectF(pad + cardW + gap, cardsTop, pad + cardW * 2 + gap, cardsTop + cardsH),
            "02 · ENEMIES NEUTRALIZED",
            "${prog.totalNeutralized}",
            "Defeated ${prog.totalDefeated} · Disabled ${prog.totalDisabled} · Hijacked ${prog.totalHijacked}",
            Color.rgb(245, 166, 72)
        )
        drawPillarCard(
            c, RectF(pad + (cardW + gap) * 2, cardsTop, w - pad, cardsTop + cardsH),
            "03 · GHOST PERFORMANCE",
            "${prog.ghostRoomsCount} / 8",
            "Rooms cleared undetected · Bypassed: ${prog.totalBypassed}",
            Color.rgb(112, 204, 252)
        )

        // Personal Stats Strip
        val stripY = cardsTop + cardsH + h * 0.036f
        c.drawText(
            "RUNS COMPLETED: ${prog.runsCompleted}    ·    BEST GHOST RUN: ${prog.bestGhostRunRooms}/8    ·    TIMES DETECTED: ${prog.totalDetections}    ·    NEUTRALIZED = DEFEATED + DISABLED + HIJACKED",
            w * 0.5f, stripY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(154, 178, 192); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.017f; letterSpacing = 0.06f
            }
        )

        // Trophies Grid (7 Meaningful Milestone & Secret Trophies!)
        val tTop = stripY + h * 0.038f
        c.drawText("MILESTONE & SECRET TROPHIES (${prog.unlockedTrophyIds.size} / ${TrophyCatalog.all.size})", pad, tTop, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 234, 242); typeface = monoType; textSize = h * 0.022f; letterSpacing = 0.14f
        })

        val gridTop = tTop + h * 0.024f
        val gridBottom = h * 0.835f
        val tCols = 2; val tRows = 4
        val tGap = h * 0.016f
        val tW = (w - pad * 2 - tGap) / tCols
        val tH = (gridBottom - gridTop - tGap * (tRows - 1)) / tRows

        TrophyCatalog.all.forEachIndexed { i, tr ->
            val col = i % tCols
            val row = i / tCols
            val l = pad + col * (tW + tGap)
            val t = gridTop + row * (tH + tGap)
            val rect = RectF(l, t, l + tW, t + tH)
            val unlocked = tr.id in prog.unlockedTrophyIds
            val tc = tr.tier.colorHex
            val ar = Color.red(tc); val ag = Color.green(tc); val ab = Color.blue(tc)

            c.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (unlocked) Color.argb(188, 18, 26, 32) else Color.argb(128, 12, 16, 20)
            })
            c.drawRoundRect(rect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (unlocked) Color.argb(230, ar, ag, ab) else Color.argb(85, 82, 96, 108)
                style = Paint.Style.STROKE; strokeWidth = if (unlocked) 2.2f else 1.4f
            })
            val bCx = l + tH * 0.50f; val bCy = rect.centerY()
            c.drawCircle(bCx, bCy, tH * 0.25f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (unlocked) Color.argb(235, ar, ag, ab) else Color.argb(72, 92, 106, 118)
            })
            val tx = l + tH * 0.92f
            val titleTxt = if (!unlocked && tr.isSecret) "SECRET TROPHY" else tr.title.uppercase()
            val descTxt = if (!unlocked && tr.isSecret) "Discover this hidden milestone in Area 1051." else tr.description
            c.drawText("${tr.tier.label}  ·  ${if (unlocked) "UNLOCKED" else "LOCKED"}", tx, t + tH * 0.31f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (unlocked) Color.rgb(ar, ag, ab) else Color.rgb(120, 136, 148)
                typeface = monoType; textSize = tH * 0.17f; letterSpacing = 0.10f
            })
            c.drawText(titleTxt, tx, t + tH * 0.59f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (unlocked) Color.rgb(238, 246, 250) else Color.rgb(152, 168, 180)
                typeface = monoType; textSize = tH * 0.21f
            })
            c.drawText(descTxt, tx, t + tH * 0.84f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(162, 182, 194); textSize = tH * 0.165f
            })
        }

        // Footer buttons
        val btnH = h * 0.072f
        val btnY = h - pad - btnH
        statsGjRect = RectF(pad, btnY, pad + w * 0.26f, btnY + btnH)
        statsBackRect = RectF(w - pad - w * 0.18f, btnY, w - pad, btnY + btnH)
        drawGlassBtn(c, statsGjRect, "GAME JOLT ACCOUNT", active = true, accent = Color.rgb(92, 224, 198))
        drawGlassBtn(c, statsBackRect, "BACK", active = true, accent = Color.rgb(118, 218, 228))
    }

    fun drawGameJoltScreen(c: Canvas, w: Float, h: Float, prog: ProgressionManager, gj: GameJoltClient) {
        c.drawColor(Color.argb(232, 6, 10, 14))
        val pad = min(w, h) * 0.048f

        c.drawText("GAME JOLT INTEGRATION", w * 0.5f, h * 0.125f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(228, 240, 246); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.052f; letterSpacing = 0.18f
        })
        c.drawText(gj.statusText, w * 0.5f, h * 0.185f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (gj.isAuthenticated) Color.rgb(96, 240, 192) else Color.rgb(245, 178, 76)
            textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.025f; letterSpacing = 0.14f
        })

        val boxW = min(w * 0.86f, 1120f)
        val boxL = (w - boxW) * 0.5f
        val boxR = boxL + boxW
        val boxTop = h * 0.235f
        val boxH = h * 0.44f
        val box = RectF(boxL, boxTop, boxR, boxTop + boxH)

        c.drawRoundRect(box, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 12, 18, 24) })
        c.drawRoundRect(box, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 98, 168, 184); style = Paint.Style.STROKE; strokeWidth = 1.8f
        })

        val lx = boxL + 36f
        val rx = boxR - 36f
        val rowStep = boxH / 6.2f
        val kP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(142, 168, 184); typeface = monoType; textSize = h * 0.019f; letterSpacing = 0.08f }
        val vP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(228, 240, 246); textAlign = Paint.Align.RIGHT; typeface = monoType; textSize = h * 0.019f }

        val rows = listOf(
            "GAME API CONFIG" to (if (gj.isAppConfigured) "GAME ID ${gj.gameId}" else "NOT SET (ENTER IN SETUP)"),
            "PLAYER ACCOUNT" to (if (gj.username.isNotBlank()) gj.username else "NOT SIGNED IN"),
            "SCORE TABLES" to "R:${gj.tableRescuedId.ifBlank { "-" }}   N:${gj.tableNeutralizedId.ifBlank { "-" }}   G:${gj.tableGhostId.ifBlank { "-" }}",
            "CLOUD SAVE" to "the_unseen_progress_v1  ·  LAST: ${gj.lastSyncText}",
            "READY TO PUSH" to "${prog.rescuedCount}/50 RESCUED · ${prog.totalNeutralized} NEUTRALIZED · ${prog.ghostRoomsCount} GHOST",
            "OFFLINE SAFETY" to "PROGRESS SAVED LOCALLY · ${prog.pendingTrophySyncIds.size} TROPHIES QUEUED"
        )
        rows.forEachIndexed { idx, (k, v) ->
            val ry = boxTop + rowStep * (idx + 0.85f)
            c.drawText(k, lx, ry, kP)
            c.drawText(v, rx, ry, vP)
        }

        val btnH = h * 0.084f
        val btnY = h * 0.725f
        val gap = w * 0.020f
        val bw = (boxW - gap * 2) / 3f
        gjSignInRect = RectF(boxL, btnY, boxL + bw, btnY + btnH)
        gjSyncRect = RectF(boxL + bw + gap, btnY, boxL + bw * 2 + gap, btnY + btnH)
        gjSignOutRect = RectF(boxL + (bw + gap) * 2, btnY, boxR, btnY + btnH)
        gjBackRect = RectF(w * 0.5f - w * 0.12f, h * 0.845f, w * 0.5f + w * 0.12f, h * 0.845f + h * 0.072f)

        drawGlassBtn(c, gjSignInRect, "SIGN IN / SETUP", active = true, accent = Color.rgb(92, 226, 240))
        drawGlassBtn(c, gjSyncRect, "SYNC NOW", active = gj.isReady && !gj.isBusy, accent = Color.rgb(74, 232, 168))
        drawGlassBtn(c, gjSignOutRect, "SIGN OUT", active = gj.hasUserCredentials, accent = Color.rgb(245, 114, 86))
        drawGlassBtn(c, gjBackRect, "BACK", active = true, accent = Color.rgb(160, 192, 206))
    }

    fun drawChapterCompleteDebrief(c: Canvas, w: Float, h: Float, prog: ProgressionManager, gj: GameJoltClient) {
        c.drawColor(Color.rgb(4, 8, 12))
        c.drawText("ESCAPED AREA 1051", w * 0.5f, h * 0.18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(232, 242, 248); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.068f; letterSpacing = 0.22f
        })
        c.drawText("FACILITY DEBRIEF · GAME JOLT: ${gj.statusText}", w * 0.5f, h * 0.245f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(112, 214, 220); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.022f; letterSpacing = 0.16f
        })

        val pad = w * 0.08f
        val gap = w * 0.022f
        val cw = (w - pad * 2 - gap * 2) / 3f
        val cy = h * 0.31f
        val ch = h * 0.28f
        drawPillarCard(c, RectF(pad, cy, pad + cw, cy + ch), "SPECIMENS RESCUED", "${prog.rescuedCount} / 50", "Remaining: ${prog.remainingCount}", Color.rgb(74, 228, 216))
        drawPillarCard(c, RectF(pad + cw + gap, cy, pad + cw * 2 + gap, cy + ch), "ENEMIES NEUTRALIZED", "${prog.totalNeutralized}", "Def:${prog.totalDefeated}  Dis:${prog.totalDisabled}  Hij:${prog.totalHijacked}", Color.rgb(245, 166, 72))
        drawPillarCard(c, RectF(pad + (cw + gap) * 2, cy, w - pad, cy + ch), "GHOST PERFORMANCE", "${prog.runGhostRoomIds.size} / 8", "Bypassed alive: ${prog.runBypassedKeys.size}", Color.rgb(112, 204, 252))

        c.drawText("TROPHIES UNLOCKED: ${prog.unlockedTrophyIds.size} / ${TrophyCatalog.all.size}", w * 0.5f, h * 0.665f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(242, 201, 76); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = h * 0.025f; letterSpacing = 0.14f
        })

        val bh = h * 0.088f
        val by = h * 0.74f
        completeRegRect = RectF(w * 0.5f - w * 0.24f, by, w * 0.5f - w * 0.015f, by + bh)
        completeMenuRect = RectF(w * 0.5f + w * 0.015f, by, w * 0.5f + w * 0.24f, by + bh)
        drawGlassBtn(c, completeRegRect, "VIEW REGISTRY", active = true, accent = Color.rgb(74, 228, 216))
        drawGlassBtn(c, completeMenuRect, "MAIN MENU", active = true, accent = Color.rgb(118, 218, 228))
    }

    private fun drawPillarCard(c: Canvas, r: RectF, label: String, bigVal: String, sub: String, accent: Int) {
        val ar = Color.red(accent); val ag = Color.green(accent); val ab = Color.blue(accent)
        c.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(192, 12, 18, 24) })
        c.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, ar, ag, ab); style = Paint.Style.STROKE; strokeWidth = 2.0f
        })
        c.drawText(label, r.centerX(), r.top + r.height() * 0.26f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(ar, ag, ab); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = r.height() * 0.115f; letterSpacing = 0.12f
        })
        c.drawText(bigVal, r.centerX(), r.centerY() + r.height() * 0.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(238, 246, 250); textAlign = Paint.Align.CENTER; typeface = monoType; textSize = r.height() * 0.30f; letterSpacing = 0.06f
        })
        c.drawText(sub, r.centerX(), r.bottom - r.height() * 0.16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(168, 194, 206); textAlign = Paint.Align.CENTER; textSize = r.height() * 0.098f
        })
    }

    private fun drawGlassBtn(c: Canvas, r: RectF, label: String, active: Boolean, accent: Int = Color.rgb(118, 212, 224)) {
        val ar = Color.red(accent); val ag = Color.green(accent); val ab = Color.blue(accent)
        c.drawRoundRect(r, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.argb(188, 20, 36, 44) else Color.argb(115, 14, 18, 22)
        })
        c.drawRoundRect(r, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.argb(225, ar, ag, ab) else Color.argb(72, 86, 100, 110)
            style = Paint.Style.STROKE; strokeWidth = if (active) 2.2f else 1.4f
        })
        c.drawText(label, r.centerX(), r.centerY() + r.height() * 0.11f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (active) Color.rgb(232, 242, 248) else Color.rgb(116, 128, 138)
            textAlign = Paint.Align.CENTER; typeface = monoType; textSize = r.height() * 0.25f; letterSpacing = 0.09f
        })
    }

    private fun drawWrappedText(c: Canvas, text: String, x: Float, yStart: Float, maxW: Float, lineH: Float, p: Paint) {
        val words = text.split(' ')
        var line = ""
        var y = yStart
        for (w in words) {
            val cand = if (line.isEmpty()) w else "$line $w"
            if (p.measureText(cand) > maxW && line.isNotEmpty()) {
                c.drawText(line, x, y, p)
                line = w
                y += lineH
            } else {
                line = cand
            }
        }
        if (line.isNotEmpty()) c.drawText(line, x, y, p)
    }
}
