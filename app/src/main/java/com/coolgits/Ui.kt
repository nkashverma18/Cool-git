package com.coolgits

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch

val Sapphire = Color(0xFF5465FF)
val Cornflower = Color(0xFF788BFF)
val BabyBlue = Color(0xFF9BB1FF)
val Periwinkle = Color(0xFFBFD7FF)
val Cyan = Color(0xFFE2FDFF)
val Night = Color(0xFF0C1033) // deep shade of sapphire for dark mode
val Script = FontFamily(Font(R.font.great_vibes))
val Cool = FontFamily(Font(R.font.coolvetica))

@Composable fun Heading(big: String, small: String) = Column {
  Text(big, fontFamily = Script, fontSize = 44.sp, lineHeight = 52.sp)
  Text(small, fontFamily = Cool, fontSize = 18.sp)
}

/** Magnetic pull toward the finger, jelly spring on release. holdMs > 0 means hold to confirm. */
@Composable fun Jelly(text: String, busy: Boolean = false, holdMs: Int = 0, onClick: () -> Unit) {
  val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
  val fill = remember { Animatable(0f) }
  var down by remember { mutableStateOf(false) }
  val press by animateFloatAsState(if (down) 1f else 0f, spring(0.3f, 300f), label = "press")
  val scope = rememberCoroutineScope()
  val click by rememberUpdatedState(onClick)
  LaunchedEffect(down) {
    if (down && holdMs > 0) { fill.animateTo(1f, tween(holdMs, easing = LinearEasing)); click(); fill.snapTo(0f) }
    else fill.animateTo(0f)
  }
  Box(Modifier
    .graphicsLayer {
      translationX = pos.value.x; translationY = pos.value.y
      scaleX = 1f + press * 0.06f + kotlin.math.abs(pos.value.x) / 500f
      scaleY = 1f - press * 0.08f + kotlin.math.abs(pos.value.y) / 300f
    }
    .clip(CircleShape).background(Sapphire)
    .drawBehind { drawRect(Night.copy(alpha = 0.45f), size = size.copy(width = size.width * fill.value)) }
    .semantics { role = Role.Button; onClick(text) { click(); true } }
    .pointerInput(busy) {
      if (!busy) awaitEachGesture {
        val start = awaitFirstDown().position
        down = true
        var moved = 0f
        while (true) {
          val c = awaitPointerEvent().changes.first()
          if (!c.pressed) { if (holdMs == 0 && moved < 40f) click(); break }
          val d = c.position - start
          moved = maxOf(moved, d.getDistance())
          c.consume()
          scope.launch { pos.snapTo(d * 0.25f) }
        }
        down = false
        scope.launch { pos.animateTo(Offset.Zero, spring(0.25f, 250f)) }
      }
    }
    .animateContentSize()
    .padding(horizontal = 22.dp, vertical = 12.dp), Alignment.Center) {
    if (busy) CircularProgressIndicator(Modifier.size(20.dp), Color.White, 2.dp)
    else Text(text, color = Color.White, fontFamily = Cool, fontSize = 16.sp)
  }
}

@Composable fun Skeleton() {
  val a by rememberInfiniteTransition(label = "s").animateFloat(0.2f, 0.6f,
    infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    repeat(7) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(BabyBlue.copy(a)))
        Box(Modifier.fillMaxWidth(if (it % 2 == 0) 0.8f else 0.55f).height(14.dp).clip(CircleShape).background(BabyBlue.copy(a)))
      }
    }
  }
}
