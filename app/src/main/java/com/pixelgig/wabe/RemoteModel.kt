package com.pixelgig.wabe

import android.app.Application
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import com.pixelgig.wabe.WebOsClient.Presence

class RemoteModel(private val app: Application) : AndroidViewModel(app) {
    val prefs = app.getSharedPreferences("webos", 0)
    val client = WebOsClient(app)
    val bt=if(android.os.Build.VERSION.SDK_INT>=28) BluetoothRemote(app) else null
    var tv by mutableStateOf(TvStore.active(prefs))
    var page by mutableStateOf(if (tv == null) "Welcome" else "")
    var volume by mutableStateOf<WebOsClient.VolumeState?>(null)
    var status by mutableStateOf<Presence>(Presence.Unknown)
    var found by mutableStateOf<List<TvDiscovery.Found>>(emptyList())
    var searching by mutableStateOf(false)
    var apps by mutableStateOf<List<WebOsClient.TvApp>>(emptyList())
    var favorites by mutableStateOf(client.loadShortcuts())
    var theme by mutableStateOf(prefs.getString("appearance","System")!!)
    var haptics by mutableIntStateOf(prefs.getInt("feedback",1))
    var awake by mutableStateOf(prefs.getBoolean("awake",false))
    var tab by mutableIntStateOf(0)
    @Volatile private var generation = 0
    private var stop: (() -> Unit)? = null
    private var pairing: (() -> Unit)? = null
    private var search: Job? = null
    private var timer: Job? = null
    private val toggle = PlayToggle()
    val online get() = (status as? Presence.Reported)?.isOn == true
    fun message(s: String) = Toast.makeText(app,s,Toast.LENGTH_SHORT).show()

    fun pause() {
        if (pairing != null) return
        generation++
        stop?.invoke()
        stop = null
        status = Presence.Unknown
        TvIpHeal.end()
    }

    fun resume() {
        if (tv == null || pairing != null || stop != null || page == "Nearby TVs") return
        val token = ++generation
        client.resumeConnection()
        TvIpHeal.begin()
        val power = client.watchPower { p ->
            viewModelScope.launch {
                if (generation != token) return@launch
                status = p
                TvIpHeal.onPresence(app,p,client.unreachableNeverOpened) {
                    viewModelScope.launch {
                        if (generation == token) {
                            tv = TvStore.active(prefs)
                            pause()
                            client.resetConnection()
                            resume()
                        }
                    }
                }
            }
        }
        val media = client.watchForegroundMedia { data ->
            viewModelScope.launch { if (token == generation) toggle.report(data) }
        }
        val audio = client.watchVolume { level ->
            viewModelScope.launch { if(token==generation) volume=level }
        }
        stop = { power(); media(); audio(); volume=null }
    }

    fun discover() {
        cancelPair()
        page = "Nearby TVs"
        search?.cancel()
        searching = true
        search = viewModelScope.launch {
            found = withContext(Dispatchers.IO) { TvDiscovery.discoverDetailed(app,lanOnly=true) }
            searching = false
        }
    }

    fun cancelPair() {
        timer?.cancel()
        if (pairing != null) {
            pairing?.invoke()
            pairing = null
            generation++
        }
    }

    fun pair(ip: String, name: String, udn: String?) {
        if (!android.util.Patterns.IP_ADDRESS.matcher(ip).matches() || ':' in ip) {
            message("Enter the IPv4 address shown on your TV")
            return
        }
        pause()
        client.resetConnection()
        val token = generation
        val existing = TvStore.match(prefs,ip,udn)
        page = "Connecting"
        pairing = client.watchForPairing(ip,{
            viewModelScope.launch { if (generation == token) page = "Allow Wabe on your TV" }
        },{ pin, key ->
            viewModelScope.launch {
                if (generation != token || pairing == null) return@launch
                timer?.cancel()
                pairing?.invoke()
                pairing = null
                TvStore.beginAdd(prefs)
                prefs.edit().putString("client_key",key).putString("tv_ip",ip).apply()
                if (existing != null) {
                    client.saveTvMac(existing.mac)
                    TvStore.syncFromPairing(prefs,existing)
                } else TvStore.addFromLive(prefs,name,udn.orEmpty())
                prefs.edit().putString("pin_" + TvStore.activeId(prefs),pin).apply()
                activate()
                val id = tv?.id
                val mac = withContext(Dispatchers.IO) { client.getMacFromDevice() }
                if (mac != null && tv?.id == id && pairing == null && client.tvMac.isBlank()) {
                    client.saveTvMac(mac)
                    TvStore.syncFromLive(prefs)
                    tv = TvStore.active(prefs)
                }
            }
        })
        timer = viewModelScope.launch {
            delay(60000)
            discover()
            message("Pairing timed out. Check the TV and try again.")
        }
    }

    fun activate(id: String? = null) {
        if(android.os.Build.VERSION.SDK_INT>=28) bt?.close()
        pause()
        client.resetConnection()
        if (id != null) TvStore.switchTo(prefs,id)
        tv = TvStore.active(prefs)
        favorites = client.loadShortcuts()
        apps = emptyList()
        page = ""
        tab = 0
        resume()
    }

    fun loadApps() {
        val token = generation
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { client.listApps() }
            if (token == generation) {
                apps = result.first
                if (apps.isNotEmpty()) {
                    val byId = apps.associateBy { it.id }
                    favorites = if (prefs.contains(TvStore.shortcutsKey(prefs)))
                        favorites.mapNotNull { byId[it.id] }
                    else client.pickDefaultShortcuts(apps,2)
                }
                result.second?.let(::message)
            }
        }
    }

    val infrared = app.getSystemService(android.hardware.ConsumerIrManager::class.java)
    var irMode by mutableStateOf(false)

    private fun transmit(key: String) {
        val code = when(key) {
            "POWER" -> 0x08
            "INPUT" -> 0x0b
            "UP" -> 0x40
            "DOWN" -> 0x41
            "LEFT" -> 0x07
            "RIGHT" -> 0x06
            "ENTER" -> 0x44
            "VOLUMEUP" -> 0x02
            "VOLUMEDOWN" -> 0x03
            "CHANNELUP" -> 0x00
            "CHANNELDOWN" -> 0x01
            "MUTE" -> 0x09
            "HOME" -> 0x7c
            "GUIDE" -> 0xa9
            "MENU" -> 0x43
            "BACK" -> 0x28
            "PLAY" -> 0xb0
            "PAUSE" -> 0xba
            "STOP" -> 0xb1
            else -> key.toIntOrNull()?.takeIf { it in 0..9 }?.plus(16)
        }
        if (code == null) { message("Unavailable over infrared"); return }
        val data = Integer.reverse(code) ushr 24
        val signal = WabeWidget.buildNecPattern(0x20df0000L or (data.toLong() shl 8) or (data xor 255).toLong())
        viewModelScope.launch {
            if (!withContext(queue) { runCatching { infrared!!.transmit(38000,signal) }.isSuccess })
                message("Infrared transmission failed")
        }
    }

    fun feedback() {
        if(haptics>0) app.getSystemService(android.os.Vibrator::class.java)?.vibrate(
            android.os.VibrationEffect.createOneShot(if(haptics==1) 14L else 32L,android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    }
    fun power() {
        feedback()
        if(irMode) { transmit("POWER"); return }
        if (online) command { client.turnOff() }
        else if (client.tvMac.isBlank()) page = "Wake-on-LAN"
        else {
            TvIpHeal.onWake()
            val token = generation
            viewModelScope.launch {
                repeat(3) {
                    if (generation != token || online) return@launch
                    val sent = withContext(Dispatchers.IO) { client.sendWakeOnLan() }
                    if (it == 0) message(if(sent) "Wake request sent" else "Check Wi-Fi and the TV MAC address")
                    delay(600)
                }
            }
        }
    }

    fun key(code: String) {
        feedback()
        if(irMode) { transmit(if(code=="TOGGLE") toggle.press() else code); return }
        if(!online && android.os.Build.VERSION.SDK_INT>=28 && bt?.ready==true){
            if(!bt.send(code)) message("Unavailable over Bluetooth")
            return
        }
        val actual = if (code == "TOGGLE") toggle.press() else code
        command { client.pressKey(actual) }
    }

    private val queue = java.util.concurrent.Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    fun command(block: () -> WebOsClient.Result) {
        if(irMode) { message("Switch to Wi-Fi in Settings"); return }
        if (!online) { message("Waiting for TV"); return }
        val token = generation
        viewModelScope.launch {
            val result = withContext(queue) { if (generation == token) block() else null }
            if (generation == token && result is WebOsClient.Result.Error) message(result.shown)
        }
    }

    override fun onCleared() {
        cancelPair()
        pause()
        queue.close()
        if(android.os.Build.VERSION.SDK_INT>=28) bt?.close()
    }
}
