<a id="top"></a>
<p align="center">
  <img src="artwork/wabe.svg" width="100%" alt="Wabe · An ad-free Android remote for LG webOS TVs">
</p>

<p align="center">
  <a href="https://raw.githubusercontent.com/pixelgig/Wabe/67349d1178944350c446a00ce9865f20d2929137/Wabe-0.1.0-alpha03.apk"><img src="artwork/download.svg" width="278" alt="Download Wabe APK"></a>
</p>
<p align="center">
  <a href="https://wabe.pixelgig.top/">Wabe website</a> · <b>0.1.0 Alpha 03</b> · Android 8.0+ · <a href="https://github.com/pixelgig/Wabe/releases/tag/v0.1.0-alpha03">Release notes and checksum</a>
</p>

<p align="center">
  <a href="#first-pairing">Pair a TV</a> · <a href="#try-the-remote">Explore controls</a> · <a href="#power-and-wake">Set up wake</a> · <a href="#troubleshooting">Get help</a> · <a href="#build-wabe">Build Wabe</a>
</p>

## Why Wabe

You sit down, reach for your phone and tap Power. The TV is asleep, so the app starts searching for a TV you paired yesterday. You wait for a connection before you can even ask the TV to wake up.

Wabe separates those two jobs. **After pairing, the remote opens while the connection recovers.** If the TV is asleep, Wabe can send a wake request using its saved network address. When the TV reports that it's on, Power sends a shutdown command.

The second goal is simple one-handed control. The directional pad sits low on the screen with Back and Home just below it. The W in the middle is Select.

## First pairing

1. [Download the APK](https://raw.githubusercontent.com/pixelgig/Wabe/67349d1178944350c446a00ce9865f20d2929137/Wabe-0.1.0-alpha03.apk) on your Android phone. If Android prompts you, allow installation from the app you used to download Wabe. You can revoke that permission afterward.
2. Turn on the TV. Connect both devices to the same trusted home Wi-Fi network.
3. Open **Find my TV** and select the TV. You can also enter its IPv4 address.
4. Select **Allow** on the television. Repeat for each phone you use.

## Try the remote

<details open>
<summary><strong>Remote · Where did the keypad go?</strong></summary>

| Control | Action |
| --- | --- |
| W | Select the highlighted item |
| 123 | Open numbers, color keys and playback controls |
| Guide | Open the program guide where supported |
| Volume | Adjust sound and see the level when the TV reports it |
| Keyboard | Send text after selecting an editable field on the TV |
| Back and Home | Leave the current screen or return to the TV home screen |
| Inputs | Request the TV's native source overlay. This is experimental and may have no effect on some firmware. |

Swipe left on the remote to switch to the touchpad. Choose Pearl, Aurora Dark, AMOLED or System in Settings.

</details>

<details>
<summary><strong>Touchpad · Move, select and scroll</strong></summary>

Drag one finger to move the pointer. Tap to select. Scroll with two fingers. Use the expand icon for extra space. Swipe right on the bottom navigation area to return to Remote.

</details>

<details>
<summary><strong>Apps · Pin a favorite</strong></summary>

Tap an icon to launch an app. Hold it to add or remove a favorite. Wabe loads the app list from the selected TV and caches artwork locally. Missing artwork gets a placeholder.

</details>

## Power and wake

Open **Settings → Wake-on-LAN**. Verify that the TV's Wi-Fi MAC address is saved. Use the wireless address for Wi-Fi, even if the TV also lists an Ethernet address. Enable mobile wake or **Turn on via Wi-Fi** on the TV if available.

Try turning the TV off, then waking it after a minute. Repeat after overnight standby. A sent packet confirms dispatch only. Network isolation, standby settings and TV hardware all affect wake behavior.

**Shortcut** · Add Wabe Power or Wabe Controls to your home screen, or add TV power in Android Quick Settings. Shortcuts check the selected TV's state briefly before acting.

## Troubleshooting

<details>
<summary><strong>My TV is on but Wabe is reconnecting</strong></summary>

Wait for the green connection indicator before pressing Power to turn it off. An unknown state triggers a wake attempt. Check guest Wi-Fi isolation and VPN routing. Try the TV's current address under Add or pair TV. If the TV's security key changed, pair again.

</details>

<details>
<summary><strong>Can I use Wabe without internet?</strong></summary>

Local controls work over the home network without an internet connection. Streaming services may still need internet. If the router is down, a compatible phone with an infrared emitter can use IR mode. Bluetooth keyboard mode is experimental.

</details>

<details>
<summary><strong>How do I try Bluetooth?</strong></summary>

On Android 9 or later, open **Settings → Bluetooth** and allow Nearby devices. Choose a paired TV or tap **Pair from TV**. Search for keyboards on your TV and choose the phone within two minutes. Approve pairing on both devices. When Wi-Fi is unavailable, compatible devices can use arrows, numbers, Back and Select. Bluetooth wake is unsupported.

</details>

<details>
<summary><strong>What stays on my phone?</strong></summary>

Wabe stores pairing keys, TV addresses, preferences and cached icons in app storage. It uses local discovery and secure webOS WebSockets on port 3001, remembering the TV public key during pairing. Local metadata and icons may use HTTP. Wabe includes no ads, account service or analytics.

</details>

[Report a TV compatibility issue](https://github.com/pixelgig/Wabe/issues/new?title=TV%20compatibility%20report&body=TV%20model%3A%0AwebOS%20version%3A%0APhone%20and%20Android%20version%3A%0ASteps%3A%0AExpected%3A%0AObserved%3A) · Please omit IP addresses, MAC addresses and pairing keys.

## Build Wabe

<details>
<summary><strong>Android Studio and command-line instructions</strong></summary>

Use JDK 17, Android SDK platform 36 and Build Tools 35.0.0. Set ANDROID_HOME or configure local.properties.

```sh
git clone https://github.com/pixelgig/Wabe.git
cd Wabe
./gradlew testDebugUnitTest assembleDebug
```

Find the development APK under `app/build/outputs/apk/debug/`. A local build uses your own signing certificate. Release signing reads KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD from the environment.

The app uses Kotlin, Jetpack Compose and OkHttp. Its Android application ID is `com.pixelgig.wabe`.

</details>

[Back to download](#top)
