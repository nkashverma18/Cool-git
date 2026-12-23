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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.TextStyle

val Sapphire = Color(0xFF5465FF)
val Cornflower = Color(0xFF788BFF)
val BabyBlue = Color(0xFF9BB1FF)
val Periwinkle = Color(0xFFBFD7FF)
val Cyan = Color(0xFFE2FDFF)
val Night = Color(0xFF0C1033) // deep shade of sapphire for dark mode
val Script = FontFamily(Font(R.font.great_vibes))
val Cool = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", 0))

val Green = Color(0xFF1FA971)
val LocalMotion = compositionLocalOf { true }

@Composable fun Heading(big: String, small: String) = Column {
  Text(big, style = TextStyle(brush = Brush.linearGradient(listOf(Sapphire, Cornflower, BabyBlue)), fontFamily = Script, fontSize = 48.sp, lineHeight = 58.sp))
  Text(small, fontFamily = Cool, fontSize = 18.sp)
}

/** Magnetic pull toward the finger, jelly spring on release. holdMs > 0 means hold to confirm. */
@Composable fun Jelly(text: String, busy: Boolean = false, holdMs: Int = 0, done: Boolean = false, onClick: () -> Unit) {
  val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
  val fill = remember { Animatable(0f) }
  var down by remember { mutableStateOf(false) }
  val press by animateFloatAsState(if (down) 1f else 0f, spring(0.3f, 300f), label = "press")
  val scope = rememberCoroutineScope()
  val motion = LocalMotion.current
  val grain = remember { java.util.Random(7).let { r -> List(220) { Offset(r.nextFloat(), r.nextFloat()) } } }
  val click by rememberUpdatedState(onClick)
  LaunchedEffect(down) {
    if (down && holdMs > 0) { fill.animateTo(1f, tween(holdMs, easing = LinearEasing)); click(); fill.snapTo(0f) }
    else fill.animateTo(0f)
  }
  Box(Modifier
    .graphicsLayer {
      translationX = pos.value.x; translationY = pos.value.y
      rotationZ = pos.value.x / 10f
      scaleX = 1f + press * 0.06f + kotlin.math.abs(pos.value.x) / 500f
      scaleY = 1f - press * 0.08f + kotlin.math.abs(pos.value.y) / 300f
    }
    .clip(CircleShape).background(if (done) SolidColor(Green) else Brush.linearGradient(listOf(Sapphire, Cornflower)))
    .drawBehind {
      drawRect(Green, size = size.copy(width = size.width * fill.value))
      drawPoints(grain.map { Offset(it.x * size.width, it.y * size.height) }, PointMode.Points, Cyan.copy(0.3f), 2f)
    }
    .semantics { role = Role.Button; onClick(text) { click(); true } }
    .pointerInput(busy, motion) {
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
          if (motion) scope.launch { pos.snapTo(d * 0.25f) }
        }
        down = false
        scope.launch { pos.animateTo(Offset.Zero, spring(0.25f, 250f)) }
      }
    }
    .padding(horizontal = 22.dp, vertical = 12.dp), Alignment.Center) {
    if (busy) CircularProgressIndicator(Modifier.size(20.dp), Color.White, 2.dp)
    else Text(text, color = Color.White, fontFamily = Cool, fontSize = 16.sp)
  }
}

@Composable fun Skeleton() {
  val moving by rememberInfiniteTransition(label = "s").animateFloat(0.2f, 0.6f,
    infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
  val a = if (LocalMotion.current) moving else 0.35f
  Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    repeat(4) {
      Box(Modifier.fillMaxWidth().height(104.dp).clip(Leaf).background(BabyBlue.copy(a)).padding(22.dp)) {
        Box(Modifier.fillMaxWidth(if (it % 2 == 0) 0.6f else 0.4f).height(18.dp).clip(CircleShape).background(Periwinkle.copy(a)))
      }
    }
  }
}

/** Two soft lights drifting behind everything. State is read only while drawing. */
@Composable fun Modifier.lights(dark: Boolean): Modifier {
  val t = if (LocalMotion.current) rememberInfiniteTransition(label = "l").animateFloat(0f, 1f,
    infiniteRepeatable(tween(7000), RepeatMode.Reverse), label = "t") else remember { mutableStateOf(0.5f) }
  return drawBehind {
    drawRect(if (dark) Night else Color.White)
    fun orb(color: Color, c: Offset) = drawCircle(Brush.radialGradient(listOf(color, color.copy(0f)), c, size.width), size.width, c)
    orb(Sapphire.copy(0.35f), Offset(size.width * t.value, size.height * 0.12f))
    orb((if (dark) BabyBlue else Periwinkle).copy(0.4f), Offset(size.width * (1f - t.value), size.height * 0.92f))
  }
}

private const val LENS = """
uniform shader content; uniform float2 size;
half4 main(float2 p) {
  float r = size.y * 0.5;
  float2 n = p - float2(clamp(p.x, r, size.x - r), r);
  float d = length(n);
  float e = smoothstep(r * 0.35, r, d);
  float2 dir = n / max(d, 0.001);
  float2 q = p - dir * e * e * r * 0.7;
  half4 c = content.eval(q);
  c.r = content.eval(q - dir * e * 6.0).r;
  c.b = content.eval(q + dir * e * 6.0).b;
  return c + half4(0.08) * e;
}
"""

/** Liquid glass: redraws what is behind, bent at the rim (Android 13+). */
@Composable fun Modifier.glass(back: GraphicsLayer): Modifier {
  val layer = rememberGraphicsLayer()
  var at by remember { mutableStateOf(Offset.Zero) }
  val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
  return onGloballyPositioned { at = it.positionInRoot() }.clip(CircleShape).drawBehind {
    layer.record { translate(-at.x, -at.y) { drawLayer(back) } }
    if (Build.VERSION.SDK_INT >= 33 && shader != null) {
      shader.setFloatUniform("size", size.width, size.height)
      layer.renderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
    drawLayer(layer)
    drawRect(Periwinkle.copy(0.16f))
  }.border(1.dp, Brush.verticalGradient(listOf(Cyan.copy(0.8f), Sapphire.copy(0.2f))), CircleShape)
}

val Leaf = androidx.compose.foundation.shape.RoundedCornerShape(36.dp, 10.dp, 36.dp, 10.dp)

/** Springs into place, one item after another. */
@Composable fun Modifier.pop(i: Int): Modifier {
  val motion = LocalMotion.current
  val p = remember { Animatable(if (motion) 0f else 1f) }
  LaunchedEffect(Unit) { kotlinx.coroutines.delay(minOf(i, 6) * 60L); p.animateTo(1f, spring(0.55f, 220f)) }
  return graphicsLayer { alpha = p.value.coerceIn(0f, 1f); translationY = (1f - p.value) * 120f; scaleX = 0.85f + 0.15f * p.value }
}

/** Card leans toward the finger. Does not consume, so click and scroll still work. */
@Composable fun Modifier.tilt(): Modifier {
  var at by remember { mutableStateOf(Offset.Zero) }
  val motion = LocalMotion.current
  val lean by animateOffsetAsState(at, spring(0.3f, 300f), label = "tilt")
  return graphicsLayer {
    rotationY = lean.x * 9f; rotationX = -lean.y * 9f
    val s = 1f - 0.04f * minOf(1f, lean.getDistance() * 2f); scaleX = s; scaleY = s
  }.pointerInput(motion) {
    if (motion) awaitEachGesture {
      val d = awaitFirstDown(requireUnconsumed = false).position
      at = Offset(d.x / size.width - 0.5f, d.y / size.height - 0.5f)
      waitForUpOrCancellation()
      at = Offset.Zero
    }
  }
}

@Composable fun SquashToggle(on: Boolean, set: (Boolean) -> Unit) {
  val x by animateDpAsState(if (on) 34.dp else 4.dp, spring(0.45f, 300f), label = "x")
  val stretch = if (x > 6.dp && x < 32.dp) 12.dp else 0.dp
  Box(Modifier.size(68.dp, 38.dp).clip(CircleShape).background(if (on) Sapphire else BabyBlue)
    .toggleable(on, role = Role.Switch, onValueChange = set)) {
    Box(Modifier.offset(x = x - stretch / 2, y = 4.dp).size(30.dp + stretch, 30.dp).clip(CircleShape).background(Cyan))
  }
}

@Composable fun SearchPill(q: String, set: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  val part by animateFloatAsState(if (open) 1f else 0f, spring(0.6f, 260f), label = "w")
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    Row(Modifier.width(52.dp + (maxWidth - 52.dp) * part.coerceIn(0f, 1f)).height(52.dp).clip(CircleShape)
      .background(Sapphire.copy(0.25f)), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ open = !open; if (!open) set("") }) {
        Icon(if (open) Icons.Rounded.Close else Icons.Rounded.Search, "Search")
      }
      if (open) BasicTextField(q, set, Modifier.weight(1f), singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = LocalContentColor.current), cursorBrush = SolidColor(Cornflower))
    }
  }
}
