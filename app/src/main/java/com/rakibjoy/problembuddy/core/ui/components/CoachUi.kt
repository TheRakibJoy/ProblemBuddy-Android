package com.rakibjoy.problembuddy.core.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.rakibjoy.problembuddy.domain.model.*

@Composable
fun openLink(): (String) -> Unit {
    val context = LocalContext.current
    return { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun CoachCard(label: String, title: String, description: String, action: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF42218D), Color(0xFF6A37D9), Color(0xFF6331CA))))) {
        Canvas(Modifier.matchParentSize()) {
            repeat(10) { i ->
                drawCircle(Color.White.copy(alpha = .115f), (38 + i * 12).dp.toPx(),
                    Offset(size.width * 1.04f, size.height * .08f), style = Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label.uppercase(), color = Color(0xFFE3D9FF), fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
            Text(title, color = Color.White, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
            Text(description, color = Color(0xFFF0EAFF), fontSize = 14.sp, lineHeight = 20.sp)
            Button(onClick, modifier = Modifier.padding(top = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF4F20AD))) {
                Text(action, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(17.dp))
            }
        }
    }
}

@Composable
fun TargetPicker(goal: Tier?, onChange: (Tier?) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, shape = RoundedCornerShape(14.dp)) {
            Text(goal?.let { "Goal · ${it.label}  ▾" } ?: "Set a rating goal  ▾")
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Practice at my level") }, onClick = { onChange(null); expanded = false })
            Tier.entries.drop(1).forEach { tier ->
                DropdownMenuItem(text = { Text("${tier.label}  ·  ${tier.floor}") },
                    onClick = { onChange(tier); expanded = false })
            }
        }
    }
}
