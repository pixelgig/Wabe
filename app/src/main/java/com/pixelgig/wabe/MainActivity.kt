package com.pixelgig.wabe

import android.os.Bundle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.semantics.*
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<RemoteModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Wabe(model) }
    }
    override fun onStart() { super.onStart(); model.resume() }
    override fun onStop() { model.pause(); super.onStop() }
}

private val violet = Color(0xFF6A39EF)
private val aurora = Brush.linearGradient(listOf(Color(0xFF67ADFF), Color(0xFF504FFF), Color(0xFF922FFF)))
private val ink @Composable get() = MaterialTheme.colorScheme.onBackground
private val accent @Composable get() = MaterialTheme.colorScheme.primary
private val face @Composable get() = MaterialTheme.colorScheme.surface
private val model = staticCompositionLocalOf<RemoteModel> { error("Missing remote") }

@Composable
fun Wabe(m: RemoteModel) {
    val dark = m.theme == "AMOLED" || m.theme == "Aurora Dark" || m.theme == "System" && isSystemInDarkTheme()
    val colors = when {
        m.theme == "AMOLED" -> darkColorScheme(background=Color.Black,surface=Color(0xFF26272D),primary=Color(0xFFC7A7FF))
        dark -> darkColorScheme(background=Color(0xFF101331),surface=Color(0xFF292E61),primary=Color(0xFFC6ABFF))
        else -> lightColorScheme(background=Color(0xFFF3F1FF),surface=Color(0xFFFCFBFF),primary=violet,onBackground=Color(0xFF191929))
    }
    val view = LocalView.current
    SideEffect {
        view.keepScreenOn = m.awake
        val window = (view.context as ComponentActivity).window
        androidx.core.view.WindowCompat.getInsetsController(window,view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme=colors) {
        CompositionLocalProvider(model provides m) {
            Surface(color=colors.background,modifier=Modifier.fillMaxSize()) {
                Box(Modifier.safeDrawingPadding().imePadding().padding(horizontal=18.dp),contentAlignment=Alignment.Center) {
                    if (m.page.isEmpty()) Remote(m) else Options(m)
                }
            }
        }
    }
}

@Composable
private fun Key(label:String, icon:ImageVector?=null, mod:Modifier=Modifier.size(56.dp),
                color:Color=ink, bg:Color=face, action:()->Unit) {
    val m = model.current
    Box(mod.shadow(3.dp,CircleShape).background(bg,CircleShape).clip(CircleShape).press {
        if(label=="Keyboard" || label=="Inputs") m.feedback()
        action()
    },contentAlignment=Alignment.Center) {
        if(icon!=null) Icon(icon,label,tint=color,modifier=Modifier.size(26.dp))
        else Text(label,color=color,fontWeight=FontWeight.SemiBold,fontSize=19.sp)
    }
}

@Composable
private fun Modifier.press(action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .94f else 1f, label="Press")
    return scale(scale).clickable(source, LocalIndication.current, role=Role.Button, onClick=action)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Remote(m:RemoteModel) {
    var full by remember { mutableStateOf(false) }
    var keypad by remember { mutableStateOf(false) }
    if (keypad) ModalBottomSheet(onDismissRequest={keypad=false},containerColor=face,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(460.dp).padding(horizontal=18.dp)) { Numbers(m) }
    }
    BackHandler(full || m.tab!=0) { if(full) full=false else m.tab=0 }
    val icons = Icons.Rounded
    val switcher = Modifier.pointerInput(m.tab,full) {
        if (!full && m.tab<2) {
            var distance=0f
            detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={
                if(distance < -64.dp.toPx()) m.tab=1
                if(distance > 64.dp.toPx()) m.tab=0
            }) { _,dx -> distance+=dx }
        }
    }
    Column(Modifier.widthIn(max=480.dp).fillMaxSize().then(if(m.tab==0) switcher else Modifier),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        if(!full) {
            Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_launcher_foreground),"Wabe",Modifier.size(52.dp).scale(1.6f))
                val state = when {
                    m.irMode -> "Infrared"
                    m.online -> "Connected"
                    android.os.Build.VERSION.SDK_INT>=28 && m.bt?.ready==true -> "Bluetooth"
                    m.status is WebOsClient.Presence.NeedsPairing -> "Pair again"
                    m.status.knownOff -> "Standby"
                    m.status is WebOsClient.Presence.Unreachable -> "Offline"
                    else -> "Reconnecting…"
                }
                Row(Modifier.weight(1f).clickable { m.page="Your TVs" },Arrangement.Center,Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(when(state){
                        "Connected" -> Color(0xFF17BE62)
                        "Reconnecting…" -> Color(0xFFFFAE20)
                        else -> Color.Gray
                    },CircleShape))
                    Column(Modifier.padding(horizontal=8.dp).weight(1f,false)) {
                        Text(m.tv?.name.orEmpty(),fontWeight=FontWeight.Bold,maxLines=1,fontSize=18.sp)
                        if(state!="Connected") Text(state,fontSize=12.sp)
                    }
                    Icon(icons.ExpandMore,null)
                }
                IconButton({m.page="Settings"}) { Icon(icons.Tune,"Settings") }
            }
            if(m.tab<2) {
                Row(Modifier.fillMaxWidth().then(if(m.tab==1) switcher else Modifier),Arrangement.SpaceBetween,Alignment.CenterVertically) {
                    Key("Power",icons.PowerSettingsNew,Modifier.size(48.dp),Color.White,Color(0xfffd343b)){m.power()}
                    Row(Modifier.shadow(3.dp,CircleShape).background(face,CircleShape).clip(CircleShape)
                        .press { m.key("INPUT") }.padding(horizontal=32.dp,vertical=12.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Icon(icons.Power,null)
                        Text("Inputs",Modifier.padding(start=8.dp),fontWeight=FontWeight.Bold)
                    }
                    Key("TV settings",icons.Settings,Modifier.size(48.dp)){m.key("MENU")}
                }
                Row(Modifier.fillMaxWidth().height(144.dp),Arrangement.spacedBy(12.dp)) {
                    Rocker("VOL",icons.Add,icons.Remove,"VOLUMEUP","VOLUMEDOWN")
                    Column(Modifier.weight(1f),Arrangement.spacedBy(10.dp)) {
                        val shape=RoundedCornerShape(24.dp)
                        val tile=Modifier.weight(1f).fillMaxWidth().shadow(3.dp,shape).background(face,shape).clip(shape)
                        Column(tile.press {m.feedback(); keypad=true},Arrangement.Center,Alignment.CenterHorizontally){
                            Text("123",fontWeight=FontWeight.Bold,fontSize=21.sp)
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                listOf(0xffef3974,0xff00b698,0xffffb220,0xff159aff).forEach {
                                    Box(Modifier.size(6.dp).background(Color(it),CircleShape))
                                }
                            }
                        }
                        Column(tile.press {m.key("GUIDE")},Arrangement.Center,Alignment.CenterHorizontally){
                            Icon(icons.FormatListBulleted,null)
                            Text("GUIDE",fontWeight=FontWeight.Bold,fontSize=12.sp)
                        }
                    }
                    Rocker("CH",icons.ExpandLess,icons.ExpandMore,"CHANNELUP","CHANNELDOWN")
                }
                Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly) {
                    Key("Mute",icons.VolumeOff,Modifier.size(48.dp)){m.key("MUTE")}
                    Key("Play or pause",icons.PlayArrow,Modifier.size(48.dp)){m.key("TOGGLE")}
                    Key("Keyboard",icons.Keyboard,Modifier.size(48.dp)){m.page="Type on TV"}
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.BottomCenter) {
            when(m.tab) {
                0 -> Dial(m)
                1 -> Pad(m,full){full=!full}
                2 -> Apps(m)
            }
        }
        if(!full) {
            if(m.tab<2) Row(Modifier.fillMaxWidth(),Arrangement.spacedBy(12.dp)){
                Key("Back",icons.Undo,Modifier.weight(1f).height(50.dp)){m.key("BACK")}
                Key("Home",icons.Home,Modifier.weight(1f).height(50.dp)){m.key("HOME")}
            }
            Row(Modifier.fillMaxWidth().then(if(m.tab==1) switcher else Modifier)) {
                listOf("Remote" to icons.SettingsRemote,"Touchpad" to icons.TouchApp,"Apps" to icons.Apps).forEachIndexed { i,(title,icon) ->
                    val selected=m.tab==i
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if(selected) accent.copy(.13f) else Color.Transparent)
                        .clickable { m.tab=i }.padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(icon,null,tint=if(selected) accent else ink)
                        Text(title,fontSize=13.sp,color=if(selected) accent else ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Rocker(label:String,a:ImageVector,b:ImageVector,up:String,down:String) {
    val m=model.current
    val shape=RoundedCornerShape(26.dp)
    Column(Modifier.weight(1f).fillMaxHeight().shadow(3.dp,shape).background(face,shape),
        Arrangement.SpaceBetween,Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).press{m.key(up)},contentAlignment=Alignment.Center){Icon(a,up)}
        val level=m.volume
        if(label=="VOL" && m.online && level!=null && !m.irMode) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(if(level.muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,"Volume")
                Text(" ${level.volume}",fontWeight=FontWeight.Bold)
            }
        } else Text(label,fontWeight=FontWeight.Bold)
        Box(Modifier.fillMaxWidth().weight(1f).press{m.key(down)},contentAlignment=Alignment.Center){Icon(b,down)}
    }
}

@Composable
private fun Dial(m:RemoteModel) {
    Box(Modifier.sizeIn(maxWidth=332.dp,maxHeight=332.dp).aspectRatio(1f)
        .shadow(5.dp,CircleShape).background(face,CircleShape),contentAlignment=Alignment.Center) {
        @Composable fun arrow(alignment:Alignment,key:String,angle:Float) {
            IconButton({m.key(key)},Modifier.align(alignment).fillMaxSize(.29f)){
                Icon(Icons.Rounded.ArrowDropUp,key,Modifier.size(50.dp).rotate(angle))
            }
        }
        arrow(Alignment.TopCenter,"UP",0f)
        arrow(Alignment.BottomCenter,"DOWN",180f)
        arrow(Alignment.CenterStart,"LEFT",-90f)
        arrow(Alignment.CenterEnd,"RIGHT",90f)
        Box(Modifier.fillMaxSize(.36f).clip(CircleShape).background(aurora).press{m.key("ENTER")},contentAlignment=Alignment.Center){
            Image(painterResource(R.drawable.ic_launcher_foreground),"Select",Modifier.fillMaxSize(),colorFilter=ColorFilter.tint(Color.White))
        }
    }
}

@Composable
private fun Pad(m:RemoteModel,full:Boolean,expand:()->Unit) {
    var fingers by remember { mutableIntStateOf(1) }
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(face)
        .pointerInput(Unit){awaitPointerEventScope {
            while(true) fingers=awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.count{it.pressed}
        }}
        .pointerInput(Unit){detectTapGestures { if(m.online && !m.irMode) {m.feedback();m.client.pointerClick()} }}
        .pointerInput(Unit){
            var scroll=0f
            detectTransformGestures { _,pan,_,_ ->
                if(m.online && !m.irMode) {
                    if(fingers>=2) {
                        scroll+=pan.y
                        val ticks=(scroll/38f).toInt()
                        if(ticks!=0){m.client.pointerScroll(0,-ticks);scroll-=38f*ticks}
                    } else {
                        scroll=0f
                        m.client.pointerMove(pan.x.toInt(),pan.y.toInt())
                    }
                }
            }
        },contentAlignment=Alignment.Center) {
        val tint=accent
        Canvas(Modifier.fillMaxSize()) {
            val step=14.dp.toPx()
            for(x in 1..(size.width/step).toInt()) for(y in 1..(size.height/step).toInt())
                drawCircle(tint.copy(.14f),1.dp.toPx(),Offset(x*step,y*step))
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.TouchApp,null,Modifier.size(46.dp),tint=accent)
            Text("Tap to select")
            if(full) Text("Scroll with two fingers",fontSize=13.sp)
        }
        IconButton(expand,Modifier.align(Alignment.TopEnd)){
            Icon(if(full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,"Toggle full screen")
        }
    }
}

@Composable
private fun Numbers(m:RemoteModel) {
    Column(Modifier.fillMaxSize(),Arrangement.SpaceEvenly) {
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){
            listOf("RED","GREEN","YELLOW","BLUE").forEachIndexed { i,key ->
                Key("ABCD"[i].toString(),mod=Modifier.size(62.dp,48.dp),color=if(i==2) Color.Black else Color.White,
                    bg=listOf(Color(0xFFEB3359),Color(0xFF14995A),Color(0xFFFFCE28),Color(0xFF2273FF))[i]){m.key(key)}
            }
        }
        "123456789−0⌫".chunked(3).forEach { line ->
            Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly) {
                line.forEach { symbol -> Key(symbol.toString(),mod=Modifier.size(82.dp,58.dp)){
                    m.key(when(symbol){'−'->"DASH";'⌫'->"BACKSPACE";else->symbol.toString()})
                }}
            }
        }
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){
            listOf("REWIND" to Icons.Rounded.FastRewind,"STOP" to Icons.Rounded.Stop,"PLAY" to Icons.Rounded.PlayArrow,"FASTFORWARD" to Icons.Rounded.FastForward).forEach { (name,icon) ->
                Key(name,icon){m.key(name)}
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Apps(m:RemoteModel) {
    LaunchedEffect(m.online){ if(m.online) m.loadApps() }
    @Composable fun tile(app:WebOsClient.TvApp) {
        val cacheKey = "${m.tv?.id}_${app.id}_${app.iconUrl.hashCode()}"
        val image by produceState<android.graphics.Bitmap?>(null,cacheKey) {
            value=withContext(Dispatchers.IO) {
                m.client.iconFor(cacheKey,app.iconUrl)
            }
        }
        val shape=RoundedCornerShape(20.dp)
        Box(Modifier.aspectRatio(1f).shadow(3.dp,shape).clip(shape).background(Color(0xff363458))
            .combinedClickable(onClickLabel="Launch ${app.title}",onClick={m.command{m.client.launchApp(app.id)}},
                onLongClickLabel="Toggle favorite",onLongClick={
                    m.favorites=if(m.favorites.any{it.id==app.id}) m.favorites.filterNot{it.id==app.id} else m.favorites+app
                    m.client.saveShortcuts(m.favorites)
                }),contentAlignment=Alignment.Center){
            val bitmap=image
            if(bitmap!=null) Image(bitmap.asImageBitmap(),app.title,Modifier.fillMaxSize(),
                contentScale=androidx.compose.ui.layout.ContentScale.Fit)
            else Icon(Icons.Rounded.Tv,app.title,Modifier.fillMaxSize(.48f),tint=Color.White)
        }
    }
    LazyVerticalGrid(GridCells.Adaptive(92.dp),Modifier.fillMaxSize(),
        contentPadding=PaddingValues(4.dp,10.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)) {
        if(m.favorites.isNotEmpty()){
            item(span={GridItemSpan(maxLineSpan)}) { Text("Favorites",fontWeight=FontWeight.Bold,fontSize=21.sp) }
            items(m.favorites,key={"fav_"+it.id}) { tile(it) }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            Text(if(m.online) "All apps" else "Connect to load apps",fontWeight=FontWeight.Bold,fontSize=21.sp)
        }
        items(m.apps,key={"app_"+it.id}) { tile(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Options(m:RemoteModel) {
    var ip by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(if(m.tv==null) "Living Room" else TvStore.nextDefaultName(m.prefs)) }
    var mac by remember(m.tv) { mutableStateOf(m.tv?.mac.orEmpty()) }
    var text by remember { mutableStateOf("") }
    fun back() {
        when(m.page) {
            "Connecting","Allow Wabe on your TV" -> m.discover()
            else -> { m.page=if(m.tv==null) "Welcome" else ""; m.resume() }
        }
    }
    BackHandler(m.page!="Welcome"){back()}
    @Composable fun entry(title:String,subtitle:String="",click:()->Unit) {
        Row(Modifier.fillMaxWidth().shadow(3.dp,RoundedCornerShape(18.dp)).background(face)
            .clickable(onClick=click).padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium)
            Text(subtitle,color=accent)
            Icon(Icons.Rounded.ChevronRight,null)
        }
    }
    @Composable fun primary(title:String,click:()->Unit) {
        Box(Modifier.fillMaxWidth().height(54.dp).clip(CircleShape).background(aurora).clickable(onClick=click),contentAlignment=Alignment.Center){
            Text(title,color=Color.White,fontWeight=FontWeight.Bold)
        }
    }
    if(m.page=="Your TVs" || m.page=="Type on TV") {
        Remote(m)
        ModalBottomSheet(onDismissRequest={back()},containerColor=face) {
            Column(Modifier.padding(18.dp).imePadding().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)){
                Text(m.page,style=MaterialTheme.typography.headlineSmall)
                if(m.page=="Your TVs") {
                    TvStore.list(m.prefs).forEach { tv ->
                        entry(tv.name,if(tv.id==m.tv?.id) "Selected" else tv.ip){m.activate(tv.id)}
                    }
                    entry("Add or pair TV"){m.discover()}
                } else {
                    OutlinedTextField(text,{text=it},Modifier.fillMaxWidth(),label={Text("Text for the selected TV field")})
                    primary("Send"){if(text.isNotBlank() && m.online) {m.command{m.client.sendText(text)};back()} else m.message("Connect and enter text first")}
                }
            }
        }
        return
    }
    Column(Modifier.widthIn(max=460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=18.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        if(m.page!="Welcome") IconButton({back()},Modifier.align(Alignment.Start)){Icon(Icons.Rounded.ArrowBack,"Back")}
        if(m.page=="Welcome" || m.page.startsWith("Allow")) Image(painterResource(R.drawable.ic_launcher_foreground),"Wabe",Modifier.size(170.dp))
        Text(if(m.page=="Welcome") "Find your LG TV" else m.page,fontSize=28.sp,fontWeight=FontWeight.Bold)
        when(m.page) {
            "Welcome" -> {
                Text("Turn on your TV and connect both devices to the same Wi-Fi.")
                primary("Find my TV"){m.discover()}
            }
            "Nearby TVs" -> {
                OutlinedTextField(name,{name=it},Modifier.fillMaxWidth(),label={Text("TV nickname")},singleLine=true)
                if(m.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                m.found.forEach { found ->
                    entry(TvStore.match(m.prefs,found.ip,found.udn)?.name ?: "LG TV",found.ip){m.pair(found.ip,name,found.udn)}
                }
                if(!m.searching && m.found.isEmpty()) Text("No TVs found. Check Wi-Fi or enter the TV address below.")
                TextButton({m.discover()}){Text("Search again")}
                OutlinedTextField(ip,{ip=it},Modifier.fillMaxWidth(),label={Text("TV IP address")},singleLine=true)
                primary("Connect"){m.pair(ip.trim(),name,null)}
            }
            "Connecting","Allow Wabe on your TV" -> {
                CircularProgressIndicator()
                Text("Use your LG remote to select Allow when prompted.")
                TextButton({back()}){Text("Cancel")}
            }
            "Settings" -> {
                entry("Theme",m.theme){
                    val options=listOf("System","Pearl","Aurora Dark","AMOLED")
                    m.theme=options[(options.indexOf(m.theme)+1)%options.size]
                    m.prefs.edit().putString("appearance",m.theme).apply()
                }
                entry("Haptics",listOf("Off","Light","Strong")[m.haptics]){
                    m.haptics=(m.haptics+1)%3
                    m.prefs.edit().putInt("feedback",m.haptics).apply()
                }
                entry("Keep screen awake",if(m.awake) "On" else "Off"){
                    m.awake=!m.awake
                    m.prefs.edit().putBoolean("awake",m.awake).apply()
                }
                Text("Connection",fontSize=21.sp,fontWeight=FontWeight.Bold)
                entry("Saved TVs",m.tv?.name.orEmpty()){m.page="Your TVs"}
                entry("Wake-on-LAN",if(m.client.tvMac.isBlank()) "Set up" else "Edit"){m.page="Wake-on-LAN"}
                if(m.infrared?.hasIrEmitter()==true) entry("Infrared",if(m.irMode) "On" else "Off"){m.irMode=!m.irMode}
                entry("Bluetooth","Experimental"){m.page="Bluetooth"}
                Text("Local Wi-Fi · "+m.client.tvIp)
            }
            "Wake-on-LAN" -> {
                Text("Enable Turn on via Wi-Fi on your TV. Enter its Wi-Fi MAC address, not the Ethernet address.")
                OutlinedTextField(mac,{mac=it},Modifier.fillMaxWidth(),label={Text("AA:BB:CC:DD:EE:FF")})
                primary("Save"){
                    if(macList(mac).isEmpty() || macList(mac).any{!Regex("(?i)([0-9a-f]{2}[:-]){5}[0-9a-f]{2}").matches(it)}) m.message("Check the MAC address")
                    else {
                        m.client.saveTvMac(mac.trim())
                        TvStore.syncFromLive(m.prefs)
                        m.tv=TvStore.active(m.prefs)
                        back()
                    }
                }
            }
            "Bluetooth" -> BluetoothOptions(m)
        }
    }
}
