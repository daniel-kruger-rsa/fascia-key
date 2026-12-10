# Changelog

Each release says whether it needs a new store release (native code changed) or only a JavaScript
update. A change to the native interface is a major version.

## 1.0.0 (10 December 2026)

Native. The first release as its own package, from the module in the Fascia Community App.

- `create`, `describe`, `exists`, `delete` and `sign` for the keys `device`, `agent` and `agent:<slot>`.
- `sign` takes an optional `title` for the Android prompt.
- A config plugin that declares `NSFaceIDUsageDescription` on iOS.
- Tested on Android hardware with Expo SDK 57. iOS is written but not yet tested on an iPhone.
