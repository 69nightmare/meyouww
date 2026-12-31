package com.meyouww.core.calls

import android.content.pm.ActivityInfo
import android.Manifest.permission.*
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.meyouww.core.data.profile.AvatarRepository
import com.meyouww.core.data.profile.ProfileRepository
import com.meyouww.core.designsystem.component.*
import com.meyouww.core.designsystem.theme.MeyouwwTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import javax.inject.Inject

/** [without]: what to do when only the camera was refused. */
@Composable internal fun permissionGate(without:(()->Unit)?=null): (Boolean,()->Unit)->Unit {
    val context=LocalContext.current
    var ready by remember { mutableStateOf<(() -> Unit)?>(null) }
    var denied by remember { mutableStateOf(false) }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result->
        val refused=result.filterValues { !it }.keys
        when {
            result.isNotEmpty() && refused.isEmpty() -> ready?.invoke()
            // A call is worth more than its picture.
            refused==setOf(CAMERA) && without!=null -> without()
            else -> denied=true
        }
        ready=null
    }
    if(denied) AlertDialog(onDismissRequest={denied=false},
        title={Text("Call permissions")},
        text={Text("Allow microphone access for calls, camera access for video and notifications for incoming calls. You can change these in App settings.")},
        confirmButton={TextButton(onClick={
            denied=false
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+context.packageName)))
        }) { Text("App settings") }},dismissButton={TextButton(onClick={denied=false}){Text("Close")}})
    return {video,action->
        val needed=buildList {
            add(RECORD_AUDIO)
            if(video)add(CAMERA)
            if(Build.VERSION.SDK_INT>=33)add(POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(context,it)!=PackageManager.PERMISSION_GRANTED }
        if(needed.isEmpty()) action()
        else if(ready==null) { ready=action;request.launch(needed.toTypedArray()) }
    }
}

@AndroidEntryPoint
class CallActivity:ComponentActivity() {
    @Inject lateinit var calls:CallManager
    @Inject lateinit var avatars:AvatarRepository
    @Inject lateinit var profiles:ProfileRepository
    private var pip by mutableStateOf(false)
    private var room by mutableStateOf("")
    private var answer by mutableStateOf(false)
    private var lockedRoom:String?=null
    private fun updateWindow(s:CallUi) {
        val current=s.id==room && s.active
        val ringing=current && s.incoming
        val locked=getSystemService(KeyguardManager::class.java)!!.isKeyguardLocked
        if(ringing && locked) lockedRoom=room
        if(!locked || !current) lockedRoom=null
        // Let only this invitation and its answered call remain above keyguard.
        if(Build.VERSION.SDK_INT>=27) {
            setShowWhenLocked(ringing || (current && lockedRoom==room))
            setTurnScreenOn(ringing)
        }
        if(ringing || (current && s.video)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    private fun open(i:Intent) {
        room=i.getStringExtra("room").orEmpty()
        answer=i.action=="answer"
        updateWindow(calls.ui.value)
        if(room.isBlank())finish()
        else if(calls.ui.value.id!=room) lifecycleScope.launch {
            val expected=room
            runCatching { calls.incoming(expected) }
            if(room==expected) {
                if(calls.ui.value.id!=room) finish() else updateWindow(calls.ui.value)
            }
        }
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent);setIntent(intent);open(intent) }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val clear=android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(clear,clear),SystemBarStyle.light(clear,clear))
        open(intent)
        val loader=AvatarLoader { path->avatars.bytes(path)?.let { BitmapFactory.decodeByteArray(it,0,it.size)?.asImageBitmap() } }
        setContent { MeyouwwTheme { CompositionLocalProvider(LocalAvatarLoader provides loader) {
            val s by calls.ui.collectAsState()
            val mine by profiles.profile.collectAsState()
            if(room==s.id && room.isNotEmpty()) {
                val permit=permissionGate { if(s.incoming && calls.ui.value.id==s.id) calls.accept(false) }
                val accept:(Boolean)->Unit={ camera->
                    val expected=s.id
                    permit(camera) { if(calls.ui.value.id==expected) calls.accept(camera) }
                }
                val capture=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r->
                    if(r.resultCode==RESULT_OK && calls.ui.value.id==room) r.data?.let(calls::share)
                }
                LaunchedEffect(s.id,s.incoming,s.video,s.finished,answer) {
                    updateWindow(s)
                    // Answered from the notification: a video call starts with the picture, unless they chose otherwise.
                    if(answer && s.incoming) { answer=false;accept(s.video && s.options.enabled("camera")) }
                }
                LaunchedEffect(s.video,s.since,s.finished,s.sharing,s.muted,(s.members.firstOrNull { it.video }?.feed?.shape?:0f)>1f) {
                    if(s.finished) { if(!pip)delay(1800);finish() }
                    else {
                        if(packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
                            runCatching { setPictureInPictureParams(params()) }
                    }
                }
                BackHandler { finish() }
                CallScreen(s,calls,pip,accept,{ finish() },{
                    if(s.camera) calls.camera(false)
                    else permit(true) { if(calls.ui.value.id==s.id) calls.camera(true) }
                },{
                    capture.launch(getSystemService(MediaProjectionManager::class.java)!!.createScreenCaptureIntent())
                },Self(mine?.displayName.orEmpty(),mine?.avatarPath),::turn)
            } else if(s.active && room!=s.id) LaunchedEffect(s.id) { finish() }
        } } }
    }
    /** For people who keep their phone from turning by itself. The next call starts as the phone is held again. */
    private fun turn() {
        val sideways=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation=if(sideways)ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    private fun eligible():Boolean {
        val s=calls.ui.value
        return s.since>0 && s.video && !s.sharing && s.options.enabled("pip")
    }
    private fun params():PictureInPictureParams {
        val s=calls.ui.value
        fun button(icon:Int,event:String,title:String)=RemoteAction(Icon.createWithResource(this,icon),title,title,action(s.id,event))
        return PictureInPictureParams.Builder().setAspectRatio(if((s.members.firstOrNull { it.video }?.feed?.shape?:0f)>1f)Rational(16,9) else Rational(9,16))
            .setActions(listOf(button(android.R.drawable.ic_lock_silent_mode,"mute",if(s.muted)"Unmute" else "Mute"),
                button(android.R.drawable.sym_call_missed,"end","End call")))
            .apply { if(Build.VERSION.SDK_INT>=31)setAutoEnterEnabled(eligible()) }.build()
    }
    override fun onStart() { super.onStart();calls.shown(true) }
    override fun onStop() { calls.shown(false);super.onStop() }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if(Build.VERSION.SDK_INT<31 && eligible()) runCatching { enterPictureInPictureMode(params()) }
    }
    override fun onPictureInPictureModeChanged(inPip:Boolean,newConfig:Configuration) {
        super.onPictureInPictureModeChanged(inPip,newConfig)
        pip=inPip
    }
}
