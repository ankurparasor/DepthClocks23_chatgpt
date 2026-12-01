package com.example.depthclock

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = getSharedPreferences("depth_clock", MODE_PRIVATE)
        setContent {
            var status by remember { mutableStateOf("Choose a photo to create its depth layers.") }
            var busy by remember { mutableStateOf(false) }
            var preview by remember { mutableStateOf<Bitmap?>(loadBitmap(File(filesDir, "depth/base.jpg"))) }
            var style by remember { mutableStateOf(store.getString("style", "glass") ?: "glass") }
            var parallax by remember { mutableFloatStateOf(store.getFloat("parallax", 1f)) }

            val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
                if (uri != null) {
                    busy = true
                    status = "Separating the foreground subject on this device…"
                    executor.execute {
                        try {
                            val source = contentResolver.openInputStream(uri).use {
                                BitmapFactory.decodeStream(it) ?: error("Could not decode this image.")
                            }
                            val scaled = downscale(source, 1800)
                            val input = InputImage.fromBitmap(scaled, 0)
                            val options = SubjectSegmenterOptions.Builder()
                                .enableForegroundBitmap()
                                .build()
                            val segmenter = SubjectSegmentation.getClient(options)
                            val result = Tasks.await(segmenter.process(input))
                            val foreground = result.foregroundBitmap
                                ?: error("The segmenter did not return a foreground image.")
                            val dir = File(filesDir, "depth").apply { mkdirs() }
                            FileOutputStream(File(dir, "base.jpg")).use {
                                scaled.compress(Bitmap.CompressFormat.JPEG, 94, it)
                            }
                            FileOutputStream(File(dir, "foreground.png")).use {
                                foreground.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            segmenter.close()
                            runOnUiThread {
                                preview = scaled
                                status = "Depth layers ready. Check the preview, then apply the wallpaper."
                                busy = false
                            }
                        } catch (e: Exception) {
                            runOnUiThread {
                                status = "Could not separate this image: ${e.message ?: "unknown error"}. Try a clear photo with a distinct subject."
                                busy = false
                            }
                        }
                    }
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF10151F))
                        .verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("DEPTH CLOCK", color = Color.White, fontSize = 27.sp)
                    Text("A layered lockscreen wallpaper for Galaxy S23", color = Color(0xFFB8C4D8))
                    Box(
                        Modifier.fillMaxWidth().height(470.dp)
                            .background(Color(0xFF202B3B)),
                        contentAlignment = Alignment.Center
                    ) {
                        preview?.let { bitmap ->
                            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
                            Column(
                                Modifier.align(Alignment.TopCenter).padding(top = 55.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("10:08", color = Color.White, fontSize = 66.sp)
                                Text("TUESDAY, 1 DECEMBER", color = Color.White, fontSize = 11.sp)
                            }
                            Text("Preview only • final layering appears on the wallpaper",
                                color = Color.White, fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp))
                        } ?: Text("Your photo preview appears here", color = Color.White)
                    }
                    Button(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                        Text("Choose photo")
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(status, color = Color(0xFFD4DCEC))
                    Text("Clock material", color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = style == "glass", onClick = {
                            style = "glass"; store.edit().putString("style", style).apply()
                        }, label = { Text("Frosted glass") })
                        FilterChip(selected = style == "emboss", onClick = {
                            style = "emboss"; store.edit().putString("style", style).apply()
                        }, label = { Text("Embossed") })
                    }
                    Text("Parallax intensity: ${(parallax * 100).toInt()}%", color = Color.White)
                    Slider(value = parallax, onValueChange = {
                        parallax = it; store.edit().putFloat("parallax", it).apply()
                    }, valueRange = 0f..1.5f)
                    Button(
                        onClick = {
                            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                    ComponentName(this@MainActivity, DepthWallpaperService::class.java))
                            }
                            startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = File(filesDir, "depth/base.jpg").exists() &&
                            File(filesDir, "depth/foreground.png").exists()
                    ) { Text("Set as live wallpaper") }
                    Text(
                        "Tip: In Samsung's wallpaper preview, choose Lock screen if offered. " +
                            "The Samsung system clock is separate; use One UI lockscreen customization " +
                            "to hide or minimize it where your software version permits.",
                        color = Color(0xFF9EACC0), fontSize = 12.sp
                    )
                }
            }
        }
    }

    private fun loadBitmap(file: File): Bitmap? =
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null

    private fun downscale(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / largest
        return Bitmap.createScaledBitmap(bitmap,
            (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
