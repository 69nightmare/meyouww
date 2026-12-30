package com.meyouww.core.calls

import android.content.Context
import android.media.*
import android.os.Build
import android.os.Handler
import android.os.Looper

internal data class Route(val id:Int,val title:String)

@Suppress("DEPRECATION")
internal class CallAudio(context:Context,private val update:(List<Route>,String)->Unit,interrupt:(Boolean)->Unit) {
    private val manager=context.getSystemService(AudioManager::class.java)!!
    private val previous=manager.mode
    private val speaker=manager.isSpeakerphoneOn
    private var tone:ToneGenerator?=null
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setOnAudioFocusChangeListener { interrupt(it!=AudioManager.AUDIOFOCUS_GAIN) }.build()
    private val changes=object:AudioDeviceCallback(){
        override fun onAudioDevicesAdded(devices:Array<out AudioDeviceInfo>) { refresh() }
        override fun onAudioDevicesRemoved(devices:Array<out AudioDeviceInfo>) { refresh() }
    }
    private fun label(type:Int)=when(type){
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER->"Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE->"Earpiece"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_BLE_SPEAKER->"Bluetooth"
        AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_USB_HEADSET->"Headphones"
        else->"Audio device"
    }
    fun start(loud:Boolean) {
        check(manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        manager.mode=AudioManager.MODE_IN_COMMUNICATION
        manager.registerAudioDeviceCallback(changes,Handler(Looper.getMainLooper()))
        if(Build.VERSION.SDK_INT>=31) {
            val devices=manager.availableCommunicationDevices
            val desired=devices.firstOrNull { label(it.type) in listOf("Bluetooth","Headphones") }
                ?:devices.firstOrNull { label(it.type)==if(loud) "Speaker" else "Earpiece" }
            desired?.let { manager.setCommunicationDevice(it) }
        } else {
            val connected=manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { label(it.type) }
            select(if("Bluetooth" in connected) 2 else if(loud && "Headphones" !in connected) 1 else 0)
        }
        refresh()
    }
    fun select(id:Int) {
        if(Build.VERSION.SDK_INT>=31) {
            manager.availableCommunicationDevices.find { it.id==id }?.let { manager.setCommunicationDevice(it) }
        } else {
            if(id==2) manager.startBluetoothSco() else manager.stopBluetoothSco()
            manager.isBluetoothScoOn=id==2
            manager.isSpeakerphoneOn=id==1
        }
        refresh()
    }
    fun refresh() {
        if(Build.VERSION.SDK_INT>=31) update(manager.availableCommunicationDevices.map { Route(it.id,label(it.type)) },
            manager.communicationDevice?.let { label(it.type) }?:"System")
        else update(buildList {
            add(Route(0,"Phone / wired"));add(Route(1,"Speaker"))
            if(manager.isBluetoothScoAvailableOffCall) add(Route(2,"Bluetooth"))
        },when { manager.isSpeakerphoneOn->"Speaker";manager.isBluetoothScoOn->"Bluetooth";else->"Phone / wired" })
    }
    fun ringback() {
        if(tone==null) tone=ToneGenerator(AudioManager.STREAM_VOICE_CALL,ToneGenerator.MAX_VOLUME)
        tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE,1200)
    }
    fun quiet() { tone?.stopTone();tone?.release();tone=null }
    fun close() {
        quiet()
        manager.unregisterAudioDeviceCallback(changes)
        if(Build.VERSION.SDK_INT>=31) manager.clearCommunicationDevice()
        else { manager.stopBluetoothSco();manager.isBluetoothScoOn=false;manager.isSpeakerphoneOn=speaker }
        manager.mode=previous
        manager.abandonAudioFocusRequest(focus)
    }
}
