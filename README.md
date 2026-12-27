# MD-200 Control (web+Android)

An editor and sound library for the BOSS MD-200 modulation pedal, as a
**[web editor](https://jonsolberg.github.io/BossMD200-Control/)** and an **[Android app](https://github.com/jonsolberg/BossMD200-Control/releases/latest)** (8.0 or later).
Sister app to [Iridium Control](https://github.com/jonsolberg/strymoniridiumcontrol) and
[Terraform Control](https://github.com/jonsolberg/wamplerterraformcontrol).

> Early version, not yet tested with a real pedal. Independent hobby project, not affiliated with BOSS or Roland.

<p align="center"><img src="docs/web-editor.webp" width="100%" alt="The web editor: the pedal and the preset library"></p>
<p align="center">
  <img src="docs/app-pedal.webp" width="32%" alt="Android app: the pedal">
  <img src="docs/app-live.webp" width="32%" alt="Android app: knob guide and live edit">
  <img src="docs/app-presets.webp" width="32%" alt="Android app: the preset library">
</p>

## Features

- Laid out like the pedal: same knobs, buttons and lights in the same places
- All 12 modes, with the PARAM knobs named after what they do in each mode
- Follows the knobs on the pedal when its MIDI OUT is connected
- Library for the 127 memories, with import, export and backup (same files in the app and on the web)
- Tap tempo, expression and CTL 1/2, plus MIDI clock in the app

## What you need

- A USB MIDI interface (or a Bluetooth LE MIDI adapter) and a TRS MIDI cable such as BOSS BMIDI-5-35.
  The pedal's USB port is only for updates.
- MD-200 firmware 1.13 or later
- For the web editor: Chrome or Edge

## Changing mode

The MD-200 has no MIDI message for its MODE knob, but recalling a memory changes the mode. Save one memory in
each mode (116–127 by default), turn on **Mode memories**, and the editor recalls the right one and sends the
knob values on top. Without them, it tells you when to turn MODE by hand.

TAP DIVISION, the insert loop and writing a memory can only be done on the pedal. *Save to pedal* sends the sound
and shows which buttons to press.

## MIDI

Factory defaults, which can be changed in the settings. Program Change 0 is MANUAL, 1–127 are the memories.

| CC | Function | CC | Function |
|---|---|---|---|
| 16 | Expression | 22 | PARAM 3 |
| 17 | RATE | 27 | Effect on/off |
| 18 | DEPTH | 80 / 81 | CTL 1 / CTL 2 |
| 19 | E.LEVEL | 82 | MEMORY/TAP |
| 20 / 21 | PARAM 1 / 2 | | |

## Building

`./gradlew assembleRelease` (JDK 17, Android SDK 35). GitHub Actions builds every push to `main`, and publishes a
release when the `SIGNING_*` secrets are set.

## Credits

The default CC numbers come from the
[Morningstar forum](https://forum.morningstar.io/t/boss-200-series-pedals/4146).
The panel lettering is [Roboto Condensed](https://fonts.google.com/specimen/Roboto+Condensed) (SIL Open Font License).

## Support

MD-200 Control is free, open source and has no ads. If you find it useful, you can
[support me on Ko-fi](https://ko-fi.com/jonsolberg) ❤️

[![Support me on Ko-fi](https://img.shields.io/badge/Ko--fi-support%20me-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/jonsolberg)

## License

Copyright © 2026 Jon Solberg

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
[GNU General Public License](LICENSE) for more details.
