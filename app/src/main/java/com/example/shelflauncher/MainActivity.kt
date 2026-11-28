package com.example.shelflauncher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ShelfLauncher() }
    }
}

data class AppItem(
    val label: String,
    val pkg: String,
    val icon: ImageBitmap,
    val base: Color,
)

private suspend fun loadApps(ctx: Context): List<AppItem> = withContext(Dispatchers.Default) {
    val pm = ctx.packageManager
    val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(q, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map {
            val bmp = it.loadIcon(pm).toBitmap(160, 160, Bitmap.Config.ARGB_8888)
            val px = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
            val c = Color(px).let { c -> if (c.alpha < 0.5f) Color(0xFF8D6E63) else c.copy(alpha = 1f) }
            AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName, bmp.asImageBitmap(), c)
        }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun ShelfLauncher() {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    LaunchedEffect(Unit) { apps = loadApps(ctx) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF2B2230), Color(0xFF14101A)))
        )
    ) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(top = 32.dp, bottom = 32.dp),
        ) {
            items(apps.chunked(4)) { row -> ShelfRow(row) { launch(ctx, it) } }
        }
    }
}

private fun launch(ctx: Context, app: AppItem) {
    ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(it)
    }
}

@Composable
fun ShelfRow(row: List<AppItem>, onOpen: (AppItem) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
        // Cuboids standing on the plank
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            for (i in 0 until 4) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                    row.getOrNull(i)?.let { CuboidIcon(it) { onOpen(it) } }
                }
            }
        }
        // Plank top surface
        Box(
            Modifier.fillMaxWidth().height(8.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFC49A6C), Color(0xFFA9784A))))
        )
        // Plank front with labels
        Row(
            Modifier.fillMaxWidth().height(26.dp).shadow(10.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF8B5E3C), Color(0xFF5E3C22))))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until 4) {
                Text(
                    row.getOrNull(i)?.label ?: "",
                    Modifier.weight(1f).padding(horizontal = 2.dp),
                    color = Color(0xFFF3E3D0), fontSize = 10.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun CuboidIcon(app: AppItem, onOpen: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val size = 56.dp; val dx = 18.dp; val dy = 14.dp

    Canvas(
        Modifier
            .size(size + dx, size + dy)
            .graphicsLayer {
                scaleX = scale.value; scaleY = scale.value
                translationY = -(scale.value - 1f) * 60f
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                scope.launch {
                    scale.animateTo(0.86f, tween(70, easing = LinearEasing))          // squash
                    scale.animateTo(1.45f, tween(130, easing = FastOutSlowInEasing))   // POP
                    onOpen()
                    delay(350)
                    scale.snapTo(1f)
                }
            }
    ) {
        val s = size.toPx(); val x = dx.toPx(); val y = dy.toPx()
        val top = Path().apply {
            moveTo(0f, y); lineTo(x, 0f); lineTo(s + x, 0f); lineTo(s, y); close()
        }
        val side = Path().apply {
            moveTo(s, y); lineTo(s + x, 0f); lineTo(s + x, s); lineTo(s, s + y); close()
        }
        drawPath(top, lerp(app.base, Color.White, 0.35f))
        drawPath(side, lerp(app.base, Color.Black, 0.45f))
        drawImage(app.icon, dstOffset = IntOffset(0, y.toInt()), dstSize = IntSize(s.toInt(), s.toInt()))
        val edge = Color.Black.copy(alpha = 0.25f)
        drawPath(top, edge, style = Stroke(1.5f)); drawPath(side, edge, style = Stroke(1.5f))
        drawRect(edge, Offset(0f, y), androidx.compose.ui.geometry.Size(s, s), style = Stroke(1.5f))
    }
}
