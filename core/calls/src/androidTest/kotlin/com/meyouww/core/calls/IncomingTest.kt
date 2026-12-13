package com.meyouww.core.calls

import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import androidx.datastore.preferences.core.*
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class IncomingTest {
    private val device=InstrumentationRegistry.getInstrumentation()
    private val ctx=device.targetContext
    private val invite=CallUi(id="demo",name="Jamie",incoming=true,video=true,remaining=45000,status="Incoming video call")

    @Test fun voiceAndVideoUsePlayableRingtoneAndFullScreenIntent() {
        val options=Options()
        ctx.channels(options)
        val channel=checkNotNull(ctx.alerts.getNotificationChannel(ctx.ringChannel(options)))
        check(channel.importance==NotificationManager.IMPORTANCE_HIGH)
        check(channel.audioAttributes.usage==AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
        check(channel.sound==ctx.ringSound(options))
        val metadata=MediaMetadataRetriever()
        try {
            metadata.setDataSource(ctx,channel.sound)
            check(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() in 44500L..45500L)
        } finally { metadata.release() }
        for(video in listOf(true,false)) {
            val n=ctx.notification(invite.copy(video=video),true)
            check(n.fullScreenIntent!=null && n.channelId==channel.id)
            check(n.category==Notification.CATEGORY_CALL && n.flags and Notification.FLAG_INSISTENT!=0)
            check(n.timeoutAfter==45000L)
        }
        check(ctx.notification(invite.copy(incoming=false),false).fullScreenIntent==null)
        val custom="content://media/internal/audio/media/42"
        val chosen=Options(preferencesOf(stringPreferencesKey("ringtone") to custom))
        check(ctx.ringSound(chosen)==Uri.parse(custom) && ctx.ringChannel(chosen)!=channel.id)
    }

    @Test fun renderIncomingScreen() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario->
            scenario.onActivity { activity->
                activity.setContent {
                    MeyouwwTheme {
                        Box(Modifier.fillMaxSize()) {
                            CallPaper()
                            CallPortrait(invite,invite.status) {}
                            Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom=14.dp),
                                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                IncomingKeys(invite,{},{})
                            }
                        }
                    }
                }
            }
            device.waitForIdleSync()
            scenario.onActivity { activity->
                val image=activity.window.decorView.drawToBitmap()
                File(ctx.getExternalFilesDir(null),"incoming.png").outputStream().use {
                    check(image.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            }
        }
    }
}
