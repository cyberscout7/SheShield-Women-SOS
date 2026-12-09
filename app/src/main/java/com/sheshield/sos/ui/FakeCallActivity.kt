package com.sheshield.sos.ui

import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sheshield.sos.core.LifecycleLogger
import com.sheshield.sos.service.NotificationHelper
import kotlinx.coroutines.delay

/** Realistic fake incoming-call screen. Shows over the lock screen. */
class FakeCallActivity : ComponentActivity() {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycle.addObserver(LifecycleLogger("FakeCallActivity"))
        showOverLockScreen()
        NotificationManagerCompat.from(this).cancel(NotificationHelper.ID_FAKE_CALL)

        val caller = intent.getStringExtra(EXTRA_CALLER) ?: "Mom"
        startRinging()
        setContent {
            FakeCallUi(caller = caller, onAccept = ::stopRinging, onEnd = { stopRinging(); finish() })
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    @Suppress("DEPRECATION")
    private fun startRinging() {
        runCatching {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        }
        vibrator = ContextCompat.getSystemService(this, Vibrator::class.java)?.also { v ->
            val pattern = longArrayOf(0, 1000, 1000)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, 0)) else v.vibrate(pattern, 0)
        }
    }

    private fun stopRinging() {
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    companion object { const val EXTRA_CALLER = "caller" }
}

@Composable
private fun FakeCallUi(caller: String, onAccept: () -> Unit, onEnd: () -> Unit) {
    var accepted by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(accepted) {
        while (accepted) { delay(1_000); seconds++ }
    }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1A237E), Color(0xFF000000)))).systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(110.dp).clip(CircleShape).background(Color(0xFF5C6BC0)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(72.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text(caller, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Text(
                if (accepted) "%02d:%02d".format(seconds / 60, seconds % 60) else "Incoming call · Mobile",
                color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp,
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 72.dp),
            horizontalArrangement = if (accepted) Arrangement.Center else Arrangement.SpaceEvenly,
        ) {
            FloatingActionButton(onClick = onEnd, containerColor = Color(0xFFE53935), shape = CircleShape, modifier = Modifier.size(72.dp)) {
                Icon(Icons.Filled.Close, "Decline", tint = Color.White)
            }
            if (!accepted) {
                FloatingActionButton(
                    onClick = { accepted = true; onAccept() },
                    containerColor = Color(0xFF43A047), shape = CircleShape, modifier = Modifier.size(72.dp),
                ) { Icon(Icons.Filled.Call, "Accept", tint = Color.White) }
            }
        }
    }
}
