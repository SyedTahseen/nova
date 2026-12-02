package com.novavpn.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.novavpn.app.ui.theme.Nova
import com.novavpn.app.ui.theme.NovaIconSize
import com.novavpn.app.ui.theme.NovaStroke

/** Icons used by settings rows. Drawn on a canvas so no icon library is needed. */
enum class SettingsGlyph { Shield, Bolt, Globe, Server, Split, Bell, Text, Data, Info, Lock, Wifi, Doc, Sliders, Chat, Alert, Apps, Network, Router, EyeOff }

@Composable
fun SettingsIcon(glyph: SettingsGlyph, color: Color, modifier: Modifier = Modifier.size(NovaIconSize.Lg)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val st = Stroke(NovaStroke.Emphasis.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        fun line(a: Offset, b: Offset) = drawLine(color, a, b, st.width, StrokeCap.Round)
        fun path(build: Path.() -> Unit) = drawPath(Path().apply(build), color, style = st)

        when (glyph) {
            SettingsGlyph.Shield -> path {
                moveTo(w * .5f, h * .12f)
                lineTo(w * .82f, h * .24f)
                lineTo(w * .82f, h * .5f)
                cubicTo(w * .82f, h * .72f, w * .65f, h * .86f, w * .5f, h * .92f)
                cubicTo(w * .35f, h * .86f, w * .18f, h * .72f, w * .18f, h * .5f)
                lineTo(w * .18f, h * .24f)
                close()
            }
            SettingsGlyph.Bolt -> path {
                moveTo(w * .56f, h * .08f)
                lineTo(w * .22f, h * .56f)
                lineTo(w * .5f, h * .56f)
                lineTo(w * .44f, h * .92f)
                lineTo(w * .78f, h * .42f)
                lineTo(w * .5f, h * .42f)
                close()
            }
            SettingsGlyph.Globe -> {
                drawCircle(color, w * .4f, p(.5f, .5f), style = st)
                drawOval(color, p(.33f, .1f), Size(w * .34f, h * .8f), style = st)
                line(p(.1f, .5f), p(.9f, .5f))
            }
            SettingsGlyph.Server -> {
                drawRoundRect(color, p(.16f, .16f), Size(w * .68f, h * .26f), CornerRadius(w * .08f), style = st)
                drawRoundRect(color, p(.16f, .58f), Size(w * .68f, h * .26f), CornerRadius(w * .08f), style = st)
                drawCircle(color, w * .03f, p(.3f, .29f), style = Fill)
                drawCircle(color, w * .03f, p(.3f, .71f), style = Fill)
            }
            SettingsGlyph.Split -> {
                path { moveTo(w * .12f, h * .5f); lineTo(w * .42f, h * .5f) }
                path { moveTo(w * .42f, h * .5f); lineTo(w * .6f, h * .26f); lineTo(w * .88f, h * .26f) }
                path { moveTo(w * .42f, h * .5f); lineTo(w * .6f, h * .74f); lineTo(w * .88f, h * .74f) }
            }
            SettingsGlyph.Bell -> {
                path {
                    moveTo(w * .22f, h * .74f)
                    lineTo(w * .78f, h * .74f)
                    moveTo(w * .3f, h * .74f)
                    lineTo(w * .3f, h * .44f)
                    cubicTo(w * .3f, h * .14f, w * .7f, h * .14f, w * .7f, h * .44f)
                    lineTo(w * .7f, h * .74f)
                }
                line(p(.43f, .86f), p(.57f, .86f))
            }
            SettingsGlyph.Text -> {
                path { moveTo(w * .18f, h * .82f); lineTo(w * .5f, h * .18f); lineTo(w * .82f, h * .82f) }
                line(p(.3f, .6f), p(.7f, .6f))
            }
            SettingsGlyph.Data -> {
                drawOval(color, p(.2f, .14f), Size(w * .6f, h * .24f), style = st)
                line(p(.2f, .26f), p(.2f, .74f))
                line(p(.8f, .26f), p(.8f, .74f))
                drawArc(color, 0f, 180f, false, p(.2f, .62f), Size(w * .6f, h * .24f), style = st)
                drawArc(color, 0f, 180f, false, p(.2f, .38f), Size(w * .6f, h * .24f), style = st)
            }
            SettingsGlyph.Info -> {
                drawCircle(color, w * .4f, p(.5f, .5f), style = st)
                line(p(.5f, .46f), p(.5f, .7f))
                drawCircle(color, w * .035f, p(.5f, .3f), style = Fill)
            }
            SettingsGlyph.Lock -> {
                drawRoundRect(color, p(.2f, .44f), Size(w * .6f, h * .42f), CornerRadius(w * .09f), style = st)
                path {
                    moveTo(w * .32f, h * .44f)
                    lineTo(w * .32f, h * .32f)
                    cubicTo(w * .32f, h * .1f, w * .68f, h * .1f, w * .68f, h * .32f)
                    lineTo(w * .68f, h * .44f)
                }
            }
            SettingsGlyph.Wifi -> {
                listOf(.2f, .34f, .48f).forEach { r ->
                    drawArc(
                        color, 225f, 90f, false,
                        p(.5f - r, .78f - r), Size(w * r * 2, h * r * 2), style = st,
                    )
                }
                drawCircle(color, w * .045f, p(.5f, .78f), style = Fill)
            }
            SettingsGlyph.Doc -> {
                drawRoundRect(color, p(.22f, .12f), Size(w * .56f, h * .76f), CornerRadius(w * .08f), style = st)
                line(p(.36f, .38f), p(.64f, .38f))
                line(p(.36f, .54f), p(.64f, .54f))
                line(p(.36f, .7f), p(.52f, .7f))
            }
            SettingsGlyph.Chat -> {
                drawRoundRect(color, p(.12f, .16f), Size(w * .76f, h * .54f), CornerRadius(w * .14f), style = st)
                path { moveTo(w * .32f, h * .7f); lineTo(w * .32f, h * .88f); lineTo(w * .54f, h * .7f) }
                drawCircle(color, w * .035f, p(.33f, .43f), style = Fill)
                drawCircle(color, w * .035f, p(.5f, .43f), style = Fill)
                drawCircle(color, w * .035f, p(.67f, .43f), style = Fill)
            }
            SettingsGlyph.Alert -> {
                path {
                    moveTo(w * .5f, h * .14f)
                    lineTo(w * .9f, h * .82f)
                    lineTo(w * .1f, h * .82f)
                    close()
                }
                line(p(.5f, .42f), p(.5f, .6f))
                drawCircle(color, w * .035f, p(.5f, .71f), style = Fill)
            }
            SettingsGlyph.Apps -> {
                val s = Size(w * .28f, h * .28f)
                val r = CornerRadius(w * .08f)
                drawRoundRect(color, p(.16f, .16f), s, r, style = st)
                drawRoundRect(color, p(.56f, .16f), s, r, style = st)
                drawRoundRect(color, p(.16f, .56f), s, r, style = st)
                drawRoundRect(color, p(.56f, .56f), s, r, style = st)
            }
            SettingsGlyph.Network -> {
                drawCircle(color, w * .1f, p(.5f, .22f), style = st)
                drawCircle(color, w * .1f, p(.22f, .74f), style = st)
                drawCircle(color, w * .1f, p(.78f, .74f), style = st)
                line(p(.46f, .31f), p(.26f, .65f))
                line(p(.54f, .31f), p(.74f, .65f))
                line(p(.33f, .74f), p(.67f, .74f))
            }
            SettingsGlyph.Router -> {
                drawRoundRect(color, p(.14f, .54f), Size(w * .72f, h * .3f), CornerRadius(w * .08f), style = st)
                line(p(.3f, .54f), p(.3f, .28f))
                line(p(.7f, .54f), p(.7f, .28f))
                drawCircle(color, w * .03f, p(.3f, .69f), style = Fill)
                drawCircle(color, w * .03f, p(.45f, .69f), style = Fill)
            }
            SettingsGlyph.EyeOff -> {
                path {
                    moveTo(w * .08f, h * .5f)
                    cubicTo(w * .3f, h * .2f, w * .7f, h * .2f, w * .92f, h * .5f)
                    cubicTo(w * .7f, h * .8f, w * .3f, h * .8f, w * .08f, h * .5f)
                }
                drawCircle(color, w * .11f, p(.5f, .5f), style = st)
                line(p(.2f, .86f), p(.8f, .14f))
            }
            SettingsGlyph.Sliders -> {
                line(p(.14f, .3f), p(.86f, .3f))
                line(p(.14f, .7f), p(.86f, .7f))
                drawCircle(Nova.Card, w * .12f, p(.36f, .3f), style = Fill)
                drawCircle(color, w * .12f, p(.36f, .3f), style = st)
                drawCircle(Nova.Card, w * .12f, p(.64f, .7f), style = Fill)
                drawCircle(color, w * .12f, p(.64f, .7f), style = st)
            }
        }
    }
}
