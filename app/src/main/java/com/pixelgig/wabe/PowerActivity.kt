package com.pixelgig.wabe

import android.app.*
import android.content.Intent
import android.os.*
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*

class PowerTile : TileService() {
    override fun onClick() {
        val intent = Intent(this,PowerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(
            PendingIntent.getActivity(this,1,intent,PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(intent)
    }
}

class PowerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client=WebOsClient(this)
        if(client.tvIp.isBlank()){
            startActivity(Intent(this,MainActivity::class.java))
            finish()
            return
        }
        lifecycleScope.launch {
            val result=withContext(Dispatchers.IO) {
                val code=intent.action
                if(code in listOf("VOLUMEDOWN","VOLUMEUP","MUTE")) {
                    return@withContext if(client.pressKey(code!!) is WebOsClient.Result.Success) null else "Could not reach TV"
                }
                val stop=client.watchPower{}
                val state=try { client.awaitPresence(900) } finally { stop() }
                when {
                    state is WebOsClient.Presence.Reported && state.isOn ->
                        if(client.turnOff() is WebOsClient.Result.Success) "Power off sent" else "Could not turn off TV"
                    state is WebOsClient.Presence.NeedsPairing -> "Pair this TV in Wabe"
                    client.tvMac.isNotBlank() -> {if(client.sendWakeOnLan()) "Wake request sent" else "Check Wi-Fi"}
                    else -> "Set up Wake-on-LAN in Wabe"
                }
            }
            if(result!=null) Toast.makeText(this@PowerActivity,result,Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
