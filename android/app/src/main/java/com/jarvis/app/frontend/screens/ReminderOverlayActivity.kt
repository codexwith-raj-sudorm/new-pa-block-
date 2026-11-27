package com.jarvis.app.frontend.screens

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.app.backend.system.ReminderReceiver

/** Lightweight transparent card shown over the current app when a reminder fires. */
class ReminderOverlayActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_REMINDER_TEXT = "reminder_text"
    }

    private val reminderId = mutableIntStateOf(-1)
    private val reminderText = mutableStateOf("Reminder!")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        updateFromIntent(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                ReminderOverlayCard(
                    text = reminderText.value,
                    onDone = { finishReminder(ReminderAction.DONE) },
                    onSnooze = { finishReminder(ReminderAction.SNOOZE) },
                    onDismiss = { finishReminder(ReminderAction.DISMISS) },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateFromIntent(intent)
    }

    private fun updateFromIntent(intent: android.content.Intent?) {
        reminderId.intValue = intent?.getIntExtra(EXTRA_REMINDER_ID, -1) ?: -1
        reminderText.value = intent?.getStringExtra(EXTRA_REMINDER_TEXT).orEmpty().ifBlank { "Reminder!" }
    }

    private fun finishReminder(action: ReminderAction) {
        when (action) {
            ReminderAction.DONE,
            ReminderAction.DISMISS -> ReminderReceiver.complete(this, reminderId.intValue)
            ReminderAction.SNOOZE -> ReminderReceiver.snooze(this, reminderId.intValue, reminderText.value)
        }
        finish()
    }
}

private enum class ReminderAction { DONE, SNOOZE, DISMISS }

@Composable
private fun ReminderOverlayCard(
    text: String,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f))
            .padding(16.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF21A2335), RoundedCornerShape(26.dp))
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "J.A.R.V.I.S. REMINDER",
                color = Color(0xFF67E8F9),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = Color(0xFFCBD5E1))
                }
                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFBAE6FD)),
                ) {
                    Text("Snooze 10m")
                }
                Button(
                    onClick = onDone,
                    modifier = Modifier.weight(0.82f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF06B6D4),
                        contentColor = Color(0xFF06202A),
                    ),
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
