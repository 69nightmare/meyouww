package com.meyouww.core.calls

import android.app.*
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/** Stands in for [CallService], which needs the whole app: started the same way, with the same types. */
class HoldingService:Service() {
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        getSystemService(NotificationManager::class.java)!!.createNotificationChannel(NotificationChannel("test","Test",NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this,1,NotificationCompat.Builder(this,"test").setSmallIcon(android.R.drawable.sym_action_call).build(),
            serviceTypes(camera=true,screen=false,call=true))
        running=true
        return START_NOT_STICKY
    }
    override fun onDestroy() { running=false;super.onDestroy() }
    companion object { @Volatile var running=false }
}
