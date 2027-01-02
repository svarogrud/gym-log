# Gym Log for Wear OS

A small watch app for Galaxy Watch4 and newer (Wear OS 3+): the current exercise, a big **Done** button for the next set, **Start / Next / Hide** for the timer, and a vibration when rest is over. Turn the bezel to pick another exercise. Hold ↶ to undo the last set.

It works with the same account as the web app, through Firebase — no phone app needed.

## One-time setup

1. In the web app: ⚙ → Account → **Watch (Wear OS)** → set a password.
2. Download `gymlog-wear.apk` from the [`wear` release](https://github.com/svarogrud/gym-log/releases/tag/wear).
3. Watch: Settings → About watch → Software → tap **Software version** 5 times → Developer options → turn on **ADB debugging** and **Wireless debugging**; note the IP:port and pair.
4. Install from the phone with an app like *Bugjaeger* or *Wear Installer 2* (same Wi‑Fi), or from a computer:
   `adb pair IP:PAIRPORT` → `adb connect IP:PORT` → `adb install gymlog-wear.apk`.
5. Open Gym Log on the watch, sign in with your email and that password.

Open the workout on the phone once (it tells the watch which exercises are in it); after that the watch works on its own.
