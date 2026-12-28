# Weather

A weather app in the look of [Escale](https://github.com/CommanderSouza/escale), and the forecast behind its weather
widget. It needs no account and no key. Its model is [Breezy Weather](https://github.com/breezy-weather/breezy-weather)
6.2.3.

<img src="docs/screenshot.png" alt="Weather: a place in light and round, in dark and square, and an official warning" width="720">

## Features

- **Now, the next hours and ten days**, with the feels-like temperature, rain, wind, humidity, dew point, pressure,
  clouds, visibility and UV. Each day opens to its hours, as charts.
- **Rain in the next two hours**, by the quarter of an hour.
- **Official warnings** for exactly this place, with what to do.
- **Air quality**, with each pollutant.
- **Sun and moon**: rise, set, day length and phase, reckoned on the phone.
- **Places**: any town, coordinates, a `geo:` link from a map, or where the phone is.
- **Notifications**, each of its own: warnings, rain soon, today in the morning, tomorrow in the evening.
- **Your way**: units for each kind of number, the source for each place, and which cards show, in which order.
- **With Escale**: its colours and corners, its weather widget fed by this app so that only one of the two asks, and its
  search to look for a place. Without Escale the colours are the phone's.
- English and Brazilian Portuguese.

## Whom it asks

| Site | For what | When |
|---|---|---|
| [Open-Meteo](https://open-meteo.com) | the forecast, the air, and towns by name | the source at the start |
| [MET Norway](https://api.met.no) | the forecast, 9 to 10 days | when you choose it |
| [FOSS Public Alert Server](https://alerts.kde.org) of KDE | official warnings | unless you turn them off |
| [OpenStreetMap](https://nominatim.org) | the name of where the phone is | when Android cannot tell it; can be turned off |

None of them needs a key. Each reads which app asks and gets the coordinates of the place with two decimals, which is about a kilometre, and sees
the phone's internet address, as every site does. A search sends the words. There are no cookies, no number that tells one
phone from another, and no trackers. **Settings > What each site learns** says the same in the app.

The position comes from Android itself, never exactly and without Google's services. In the background the app looks only at
the first place, every few hours, or never if you choose so.

## Left out

Breezy Weather has more than fifty sources, some for one country alone, some with a key; pollen; its own widgets, icon packs
and a live wallpaper. Here the two sources that cover the world are enough, and Escale's widget is the widget.

## Build

```sh
mise exec -- gradle testDebugUnitTest assembleDebug
```

`gradle :app:recordRoborazziDebug` draws the screens into `app/src/test/screenshots`. `fish tools/release.fish` publishes the
version in `app/build.gradle.kts`, signed with the key in `~/.secrets/`. Where things are and what was never tried is in
[docs/handoff.md](docs/handoff.md).

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).

## Credits

The data:

- Weather data by [Open-Meteo.com](https://open-meteo.com) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)). The
  air is from the [Copernicus Atmosphere Monitoring Service](https://atmosphere.copernicus.eu), and the towns from
  [GeoNames](https://www.geonames.org), both through Open-Meteo.
- Forecasts from [MET Norway](https://www.met.no/en) (NLOD 2.0 and CC BY 4.0).
- Warnings from the weather services themselves, gathered by the [FOSS Public Alert Server](https://invent.kde.org/webapps/foss-public-alert-server).
- Names of places © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (ODbL).

The code, with thanks:

- [Breezy Weather](https://github.com/breezy-weather/breezy-weather) (LGPL-3.0): which facts to show and in which order, and
  the levels of the air's pollutants (`Feel.kt`). None of its names, pictures or icons are used, and this is not a version of it.
- [Kvaesitso](https://github.com/MM2-0/Kvaesitso) by MM2-0 (GPL-3.0), which Escale is made from: the animated weather icons.
- [commons-suncalc](https://github.com/shred/commons-suncalc) by Richard Körber (Apache-2.0): sun and moon.
- [Jetpack Compose and Material 3](https://developer.android.com/jetpack/androidx) (Apache-2.0): the interface.
- [Material Symbols](https://github.com/google/material-design-icons) (Apache-2.0): the icons.
- [Kotlin coroutines and serialization](https://github.com/Kotlin) (Apache-2.0): background work and JSON.
