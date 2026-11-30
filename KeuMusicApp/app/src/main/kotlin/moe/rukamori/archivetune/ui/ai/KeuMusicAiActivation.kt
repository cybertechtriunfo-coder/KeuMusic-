/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | First-run activation experience
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val KeuAiCyan = Color(0xFF00D9FF)
private val KeuAiDeep = Color(0xFF061321)
private val KeuAiPanel = Color(0xFF0B2030)

@Composable
fun KeuMusicAiActivationOverlay(enabled: Boolean) {
    val context = LocalContext.current
    var showActivation by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            showActivation = false
            return@LaunchedEffect
        }
        val prefs = context.getSharedPreferences("keumusic_ai_runtime", android.content.Context.MODE_PRIVATE)
        if (!prefs.getBoolean("activation_v2_presented", false)) {
            prefs.edit().putBoolean("activation_v2_presented", true).apply()
            showActivation = true
        }
    }

    if (enabled && showActivation) {
        Dialog(
            onDismissRequest = { showActivation = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            KeuMusicAiActivationContent(
                onStart = { showActivation = false },
                onSkip = { showActivation = false },
            )
        }
    }
}

@Composable
private fun KeuMusicAiActivationContent(
    onStart: () -> Unit,
    onSkip: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "keuAiActivation")
    val pulse by transition.animateFloat(
        initialValue = 0.58f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_500),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "keuAiActivationPulse",
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = KeuAiDeep,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF071B2B), KeuAiDeep, Color(0xFF030A12)),
                    ),
                ),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.22f)
                val radius = size.minDimension * 0.22f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(KeuAiCyan.copy(alpha = 0.16f * pulse), Color.Transparent),
                        center = center,
                        radius = radius * 1.8f,
                    ),
                    radius = radius * 1.8f,
                    center = center,
                )
                drawCircle(
                    color = KeuAiCyan.copy(alpha = 0.38f * pulse),
                    radius = radius * 0.82f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = radius * 1.12f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawArc(
                    color = KeuAiCyan.copy(alpha = 0.9f),
                    startAngle = -35f,
                    sweepAngle = 105f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .shadow(18.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF123D52), Color(0xFF0A1D32)),
                            ),
                        )
                        .border(1.dp, KeuAiCyan.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "K",
                        color = Color.White,
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Black,
                    )
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(
                            color = KeuAiCyan.copy(alpha = pulse),
                            radius = size.minDimension * 0.47f,
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    text = "KEUMUSIC IA",
                    color = KeuAiCyan,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing * 1.4f,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Seu KeuMusic está ficando mais inteligente.",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Uma nova camada de inteligência para ajudar você a descobrir e aproveitar melhor cada parte do aplicativo.",
                    color = Color(0xFFB5C9D8),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(26.dp))

                ActivationFeatureCard(
                    symbol = "♫",
                    title = "Sua música, mais fácil",
                    description = "Acesso rápido aos controles e à sua experiência musical.",
                )
                Spacer(Modifier.height(10.dp))
                ActivationFeatureCard(
                    symbol = "⌕",
                    title = "Descubra novidades",
                    description = "Explore músicas, artistas, rádios e conteúdos do KeuMusic.",
                )
                Spacer(Modifier.height(10.dp))
                ActivationFeatureCard(
                    symbol = "✦",
                    title = "Ajuda dentro do app",
                    description = "Orientação para encontrar recursos e conhecer melhor o aplicativo.",
                )

                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KeuAiCyan,
                        contentColor = Color(0xFF00131B),
                    ),
                ) {
                    Text("ATIVAR E CONTINUAR", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onSkip) {
                    Text("Agora não", color = Color(0xFF9FB7C8))
                }
                Text(
                    text = "Sem holograma. Sem voz. Você continua no controle.",
                    color = Color(0xFF6F8798),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ActivationFeatureCard(
    symbol: String,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(KeuAiPanel.copy(alpha = 0.92f))
            .border(1.dp, Color(0xFF1A4053), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(KeuAiCyan.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol,
                color = KeuAiCyan,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = 13.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                color = Color(0xFFA9BFCE),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
