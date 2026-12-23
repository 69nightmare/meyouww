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
import com.meyouww.core.designsystem.component.kasukabeBackdrop
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import org.junit.Test
import org.junit.runner.RunWith
import android.provider.MediaStore
import android.content.ContentValues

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
                        Column(Modifier.fillMaxSize().kasukabeBackdrop(garden=true).safeDrawingPadding(),horizontalAlignment=Alignment.CenterHorizontally,
                            verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            CallHead(invite,"","",over=false,beside=false) {}
                            Box(Modifier.fillMaxWidth().weight(1f)) {
                                Strung(invite,Self("Sam"))
                                WhityWaits(invite)
                            }
                            IncomingKeys(invite,{},{})
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }
            }
            device.waitForIdleSync()
            scenario.onActivity { activity->
                val image=activity.window.decorView.drawToBitmap()
                // Gradle uninstalls the test package (including app-specific files) on completion.
                if(android.os.Build.VERSION.SDK_INT<29) return@onActivity
                val values=ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME,"incoming.png")
                    put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/MeyouwwTest")
                }
                val uri=checkNotNull(ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
                checkNotNull(ctx.contentResolver.openOutputStream(uri)).use {
                    check(image.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            }
        }
    }
}
