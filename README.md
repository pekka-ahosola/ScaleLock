# ScaleLock

Locks the apps you choose each morning until you step on your smart scale. After the weigh-in, an optional timer keeps them locked a little longer, so there is time for a morning routine before the phone takes over.

I built the first version to get myself out of bed, and it worked, so this is a simple version anyone can use.

## How it works

1. You choose the apps to lock and the hours, for example 05:00 to 11:00.
2. In the morning, opening one of those apps shows a lock screen instead.
3. You step on your scale. Its app saves the weigh-in to Health Connect, and ScaleLock sees it.
4. Your morning timer runs, then everything opens for the rest of the day.

## What you need

- Android 9 or newer, with Health Connect
- A scale whose app saves weight to Health Connect

## Never locked out

- The lock always ends at the time you set, even without a weigh-in.
- Phone, messages, alarm, settings, home screen and keyboard can't be locked.
- "Can't weigh in today?" unlocks the day after a one-minute wait.

## Privacy

- No internet permission, ads, accounts or tracking.
- ScaleLock uses the time of your weigh-in and the name of the app that saved it. It never shows or saves your weight.
- The Accessibility service only sees which app is open. It can't read what is on the screen.

## Installing the APK

Android may grey out the Accessibility switch for apps installed outside a store. If so, open **Settings → Apps → ScaleLock → ⋮ → Allow restricted settings**, then try again.

## Building

```bash
./gradlew assembleDebug        # build the app
./gradlew testDebugUnitTest    # run the tests
```

## Licence

MIT, see [LICENSE](LICENSE).
