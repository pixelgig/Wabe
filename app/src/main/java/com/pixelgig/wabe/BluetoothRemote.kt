package com.pixelgig.wabe

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@RequiresApi(28)
@SuppressLint("MissingPermission")
class BluetoothRemote(private val context:Context) : BluetoothProfile.ServiceListener {
    private val adapter=context.getSystemService(BluetoothManager::class.java)?.adapter
    private var hid:BluetoothHidDevice?=null
    private var host:BluetoothDevice?=null
    var state by mutableStateOf("Disconnected")
    var ready by mutableStateOf(false)
    var devices by mutableStateOf<List<BluetoothDevice>>(emptyList())
    var registered by mutableStateOf(false)
    private val handler=android.os.Handler(context.mainLooper)
    private var active=false
    private val prefs=context.getSharedPreferences("webos",0)
    private val savedHost get()="bluetooth_"+TvStore.activeId(prefs)
    private var incoming=false
    private var epoch=0
    private fun timeout(message:String) {
        val ticket=++epoch
        handler.postDelayed({ if(ticket==epoch && !ready) state=message },15000)
    }
    private fun callback(proxy:BluetoothHidDevice)=object:BluetoothHidDevice.Callback(){
        override fun onAppStatusChanged(device:BluetoothDevice?,available:Boolean) {
            if(proxy!==hid) return
            epoch++
            registered=available
            ready=false
            if(!available){state="Android stopped keyboard sharing. Tap Retry.";return}
            refresh()
            val saved=prefs.getString(savedHost,null)
            val previous=devices.firstOrNull { it.address==saved }
            if(previous!=null && previous in devices) connect(previous)
            else state=if(devices.isEmpty()) "Ready to pair from TV" else "Select your TV or pair a new one"
        }
        override fun onConnectionStateChanged(device:BluetoothDevice,status:Int) {
            if(proxy!==hid) return
            if(device!=host) {
                if(!incoming || status !in listOf(BluetoothProfile.STATE_CONNECTING,BluetoothProfile.STATE_CONNECTED)) return
                host=device
            }
            ready=status==BluetoothProfile.STATE_CONNECTED
            state=when(status){
                BluetoothProfile.STATE_CONNECTED -> {
                    epoch++
                    prefs.edit().putString(savedHost,device.address).apply()
                    incoming=false
                    refresh()
                    "Connected to ${device.name ?: "TV"}"
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    timeout("TV did not respond. Try pairing from the TV.")
                    "Connecting to ${device.name ?: "TV"}…"
                }
                else -> {epoch++; "Disconnected. Select the TV to retry."}
            }
        }
    }
    fun refresh(){
        devices=adapter?.bondedDevices.orEmpty().sortedBy { it.name }
    }
    fun pairing(enabled:Boolean) {
        incoming=enabled
        state=if(enabled) "On the TV, search for Bluetooth keyboards and choose this phone." else "Discoverability canceled"
        if(enabled) {
            handler.postDelayed({incoming=false;if(!ready) state="Pairing window closed. Tap Pair from TV to retry."},120000)
        }
    }
    fun start() {
        if(ready) return
        if(adapter?.isEnabled!=true){state="Turn on Bluetooth, then tap Retry.";return}
        if(registered){refresh();return}
        active=true
        state="Starting Bluetooth keyboard…"
        timeout("Android did not start keyboard sharing. Check Bluetooth HID support.")
        if(adapter.getProfileProxy(context,this,BluetoothProfile.HID_DEVICE)!=true)
            state="Keyboard sharing is unavailable on this phone"
    }
    override fun onServiceConnected(profile:Int,proxy:BluetoothProfile) {
        if(!active){adapter?.closeProfileProxy(profile,proxy);return}
        hid=proxy as BluetoothHidDevice
        // USB HID keyboard, one modifier byte, reserved byte and six usage slots.
        val descriptor="05 01 09 06 A1 01 05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02 95 01 75 08 81 01 95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00 C0"
            .split(" ").map{it.toInt(16).toByte()}.toByteArray()
        val info=BluetoothHidDeviceAppSdpSettings("Wabe","TV keyboard","Pixelgig",BluetoothHidDevice.SUBCLASS1_KEYBOARD,descriptor)
        if(!proxy.registerApp(info,null,null,context.mainExecutor,callback(proxy))) state="HID unavailable"
    }
    override fun onServiceDisconnected(profile:Int){hid=null;registered=false;ready=false;state="Disconnected"}
    fun connect(device:BluetoothDevice){
        val proxy=hid ?: return
        if(proxy.getConnectionState(device)==BluetoothProfile.STATE_CONNECTED){
            prefs.edit().putString(savedHost,device.address).apply()
            host=device;ready=true;state="Connected to ${device.name}";return
        }
        incoming=false
        host?.takeIf { it!=device }?.let { proxy.disconnect(it) }
        ready=false
        host=device
        state="Connecting to ${device.name ?: "TV"}…"
        if(runCatching { proxy.connect(device) }.getOrDefault(false))
            timeout("TV did not respond. Try pairing from the TV.")
        else { epoch++;state="Android declined the connection. Try Pair from TV." }
    }
    fun send(key:String):Boolean {
        val device=host ?: return false
        val usage=when(key){
            "UP"->82; "DOWN"->81; "LEFT"->80; "RIGHT"->79; "ENTER"->40; "BACK"->41
            "BACKSPACE"->42; "HOME"->74; "TOGGLE"->44; "0"->39
            else -> key.toIntOrNull()?.takeIf{it in 1..9}?.plus(29) ?: return false
        }
        val report=ByteArray(8)
        report[2]=usage.toByte()
        return hid?.sendReport(device,0,report)==true && hid?.sendReport(device,0,ByteArray(8))==true
    }
    fun disconnect(){
        prefs.edit().remove(savedHost).apply()
        close()
    }
    fun close(){
        handler.removeCallbacksAndMessages(null)
        active=false
        incoming=false
        registered=false
        ready=false
        hid?.let { proxy ->
            host?.let { proxy.disconnect(it) }
            proxy.unregisterApp()
            adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE,proxy)
        }
        hid=null
        host=null
        devices=emptyList()
        state="Disconnected"
    }
}

@SuppressLint("MissingPermission")
@Composable
fun BluetoothOptions(m:RemoteModel) {
    val context=LocalContext.current
    if(Build.VERSION.SDK_INT<28){Text("Requires Android 9 or newer");return}
    val bt=m.bt ?: return
    val discover=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        if(it.resultCode<=0) bt.pairing(false)
    }
    fun advertise(){
        bt.pairing(true)
        runCatching {
            discover.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120))
        }.onFailure { bt.pairing(false);m.message("Android cannot start discoverability") }
    }
    val advertisePermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it) advertise() else m.message("Allow Nearby devices to pair from the TV")
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it) bt.start() else m.message("Allow Nearby devices to connect")
    }
    fun begin(){
        if(Build.VERSION.SDK_INT>=31) permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        else bt.start()
    }
    LaunchedEffect(bt){if(!bt.ready) begin()}
    Text("Bluetooth keyboard · Experimental")
    Text(bt.state)
    if(bt.registered && !bt.ready){
        Button({
            if(Build.VERSION.SDK_INT>=31) advertisePermission.launch(Manifest.permission.BLUETOOTH_ADVERTISE)
            else advertise()
        }){Text("Pair from TV")}
        Text("Choose this phone in the TV’s Bluetooth keyboard menu within two minutes. Accept pairing on both devices.")
        TextButton({bt.refresh()}){Text("Refresh paired devices")}
        bt.devices.forEach { device -> Button({bt.connect(device)}){Text("Connect to ${device.name ?: device.address}")} }
    }
    if(!bt.registered) Button({begin()}){Text("Retry")}
    Text("Arrows, numbers, Back and OK use Bluetooth when Wi-Fi is unavailable. Power requires Wi-Fi.")
    TextButton({context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))}){Text("Android Bluetooth settings")}
    if(bt.registered) TextButton({bt.disconnect()}){Text("Disconnect")}
}
