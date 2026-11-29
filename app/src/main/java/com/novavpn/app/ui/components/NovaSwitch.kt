package com.novavpn.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.novavpn.app.ui.Motion
import com.novavpn.app.ui.theme.Nova

/** On/off switch in the app's style. Display only: put the click on the row that contains it. */
@Composable
fun NovaSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) Nova.Lime else Nova.CardRaised, tween(Motion.Short), label = "switchTrack")
    val edge by animateColorAsState(if (checked) Nova.Lime else Nova.CardBorder, tween(Motion.Short), label = "switchEdge")
    val thumb by animateColorAsState(if (checked) Nova.Black else Nova.TextMuted, tween(Motion.Short), label = "switchThumb")
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, tween(Motion.Short), label = "switchX")
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(track)
            .border(1.dp, edge, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = x - 1.dp).size(24.dp).clip(CircleShape).background(thumb))
    }
}
