# Changelog

Each release says whether it needs a new store release (native code changed) or only a JavaScript
update. A change to the native interface is a major version.

## 1.1.0 (10 December 2026)

Native: needs a new build. The native interface is unchanged, so code written for 1.0.0 still works.

- **Failures have distinct codes, the same on both platforms:** `unlock_cancelled`, `unlock_locked_out`,
  `unlock_unavailable`, `unlock_failed`, `no_device_lock` and `key_invalidated`, beside `no_key`,
  `unknown_key`, `sign_failed` and `key_failed`. In 1.0.0 iOS reported every signing failure, a
  cancelled prompt included, as `key_failed`; Android reported a key invalidated by removing the
  screen lock as `sign_failed`, and an app in the background as `no_activity`.
- **`describe` reads where the key is from the key itself.** On iOS 1.0.0 assumed the Secure Enclave
  outside a simulator. On Android before API 31, a phone with StrongBox now reports `hardware`,
  because Android does not say which of StrongBox or the TEE holds the key; 1.0.0 said `tee`.
- **`npm run check` fails if `build/` is not what `src/` compiles to.** The README says the release
  relies on `build/` being committed, and lists the phones each release is tested on, the commit of
  each tag, and the feeds.

## 1.0.0 (10 December 2026)

Native. The first release as its own package, from the module in the Fascia Community App.

- `create`, `describe`, `exists`, `delete` and `sign` for the keys `device`, `agent` and `agent:<slot>`.
- `sign` takes an optional `title` for the Android prompt.
- A config plugin that declares `NSFaceIDUsageDescription` on iOS.
- Tested on Android hardware with Expo SDK 57. iOS is written but not yet tested on an iPhone.
