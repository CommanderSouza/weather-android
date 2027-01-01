# Handoff

For Claude Code on Ricardo's machine, from a Duet session. Written 2026-12-28 on branch `duet/weather`.

Weather is one of Escale's companion apps, new and not released: version 0.1.0, no tag, no key, nothing on any phone yet.
Escale's side is on its branch `duet/weather`. The rules and the look are Escale's: `docs/handoff.md` and `docs/look.md` there.

## Where things are

- `local/weather/core`: no Android in it. The two sources, the warnings, days, units, and sun and moon. One set of weather
  codes, `Sky`, and metric units all the way; units are only chosen in `Show.kt`, where numbers become text.
- `Station.kt`: the whole state, what is asked when, and what is kept (`settings.json` and `weather.json`).
- `Here.kt`: the position. `LookJob.kt` and `News.kt`: the background and the notifications.
- `ShareWithEscale.kt`: what Escale gets. The call is described in Escale's `docs/integrations.md`.
- `local/escale/…`: copies of Escale's client files, unchanged. Change every copy together.

## Read these first, as a mistake there hurts most

1. **`Station.kt`**: `fetch` and `look`. Escale asks for the forecast whenever this app says it changed, and that asks the
   site again when the forecast is old. Only `if (new != before)` keeps the two from going round for ever.
2. **`Here.kt`** and `Station.follow`: which permission allows what, and that an old position stays when none is found.
3. **`Warnings.kt`**: which warnings are meant for this place (polygons and circles), and which of two languages is shown.
4. **`News.kt`** and `LookJob.kt`: each warning is told once; the alarms for today and tomorrow plan themselves again.
5. **`OpenMeteo.kt`**: rain and chances are sums of the hour *before* the time they carry, so they move one hour back.

## Order of merging

1. Read this branch and make it `main` here.
2. Make the release key (`~/.secrets/weather-android.jks` and `.pass`, as for Echoppe) and build the release.
3. In Escale, put the SHA-256 of that key's certificate in `CompanionApp.Weather`, in place of the zeros. Until then a
   released Escale does not trust the app; debug builds signed with one key do talk.
4. Merge Escale's branch, and choose the Weather app as provider in its weather settings on the phone.

The other new apps' branches touch the same lists in Escale (`CompanionApp`, `ThemeContract.clients`, `SearchableApp`,
`docs/integrations.md`): keep every entry.

## Choices

- **Two sources instead of Breezy's fifty**: Open-Meteo picks the best model for each place, and MET Norway is a second
  opinion from somebody else. Neither needs a key. A third is one more file like `MetNorway.kt` and an entry in `Source`.
- **Warnings** come from KDE's public alert server, which gathers those of many countries, INMET's among them.
- **No Google and no HTTP library**: Android's `LocationManager`, `Geocoder` and `HttpURLConnection`.
- **Only the coarse position** is asked for, as the coordinates are cut to two decimals anyway.
- **No home screen widget of its own**, as Escale's shows the same forecast. Also left out: pollen, sources for one
  country, icon packs, the live wallpaper.
- The background looks only at the first place, every two hours at the start, through Android's `JobScheduler`.
- The app is called Weather, and Tempo in Portuguese; `local.weather.android` is a working name. It cannot change after a release.

## Checked here

The 95 tests and pictures pass, and lint finds no errors (its hints: newer libraries, `toUri`, a context in `Station`). The minified
release builds, without a key and at 2.9 MB, but was never started. `app/proguard-rules.pro` exists for one missing annotation of
suncalc. On Escale's side the modules with changes compile and their tests pass; the whole launcher was not put together.

## Test build 1, 2026-12-31

He asked for APKs to try: `weather-test-1.apk`, the debug build `local.weather.android.debug` with Android's debug mode off, as that makes an app slow, signed with a key made for the test (`adb run-as` needs a normal debug build,
and one signed with another key goes on only after this one is removed). It follows **the Escale he has
at home**, 0.27.0: `EscaleTheme.kt` is the copy of Camera and Files, in which a debug app asks the Escale that is the home screen. A release asks as before; take it into Escale's reference copy, or drop it here.
That Escale knows nothing of this app yet, so its widgets and search wait for `duet/companions`. Besides, a row without an action no longer swallows taps (`Line` in `Look.kt`), which Files had on a phone. All tests of the app passed again.

Started for the first time, on an emulator (Android 16, x86-64, very slow). It starts on its first page. The sites were still closed to the session on 2026-12-31, so **no forecast has ever been read from a real site**; that stays the first thing to try.

## Never tried

- **The real sites.** The session's network was closed to all of them. Every answer in the tests was written by hand from
  the sites' documentation, so a field may be named or shaped otherwise. This is the first thing to try.
- **A phone.** On an emulator only what stands above.
- The position, with microG and without; Android's geocoder; the permission for the background.
- The notifications, the alarms and the background work, also after a restart.
- Escale and the app talking to each other. Each side was only tested against made-up answers.
- `tools/release.fish`, which is Echoppe's with other names.

## To test on a phone

1. Start it for the first time and use the position; then refuse the permission and type a town.
2. Compare the first screen with another weather app: temperature, rain by the hour, sunrise, and the wind's direction.
3. Change to MET Norway in the settings, and back.
4. Add a place far away: its hours have to be in its own time.
5. Look for a place that has a warning now, and open it.
6. Aeroplane mode: the old forecast stays, with a line that says why it is not new.
7. Turn on all notifications, and set today's to two minutes from now. Restart the phone and look whether they still come.
8. In Escale, choose the Weather app as provider. The widget shows the same numbers, a tap opens the app, and a change of
   the first place reaches the widget at once.
9. In Escale's search, turn on "Weather" among the apps to search in, and look for a town.
10. Change Escale's palette and roundness with the app open. Then try large text and TalkBack.
11. All of it once more in the **release** build, which is minified.
