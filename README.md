# @fascia/key-expo

The Fascia passport key in the phone's secure hardware, as an Expo module. It makes an EC P-256 key in
the Android Keystore (StrongBox where the phone has one, the TEE otherwise) or the iOS Secure
Enclave, and signs with it. The private key never leaves the hardware and never reaches JavaScript.
The package has no runtime dependencies.

A host app that carries the Fascia passport uses it with `@fascia/passport-core`: the core makes the
passport, its key card and its presentations; this module holds the key they are signed with.

Licence: [Apache-2.0](LICENSE). Security reports: [SECURITY.md](SECURITY.md).

## Which version for which Expo SDK

Pin an exact version. A change to the module's native interface is a major version, so it never
arrives inside a version you have already pinned.

| Module | Expo SDK | React Native | Android | iOS |
| --- | --- | --- | --- | --- |
| 1.1.0 | 57 | 0.86 | Tested on hardware (see below) | Written, not yet tested on an iPhone |
| 1.0.0 | 57 | 0.86 | Tested on hardware (see below) | Written, not yet tested on an iPhone |

A row is added for each release and each Expo SDK it is tested with, before a host is asked to build
against it. An SDK not in the table is not supported yet, even if the module happens to build.

**Tested on.** Each release is tested on these phones before it is tagged. A phone is added when a
release has been run on it.

| Phone | System | Hardware the key got | Releases run on it |
| --- | --- | --- | --- |
| Samsung Galaxy S21 Ultra (SM-G998B) | Android 15, API 35 | StrongBox | 1.0.0, 1.1.0 |

Each row names the releases run on that phone. A release not named there has not been run on it.
No iPhone has run any release yet.

No phone without StrongBox has been tested yet. On such a phone the key is made in the TEE instead,
and `describe` reports `tee`.

## Releases

| Tag | Commit |
| --- | --- |
| `v1.1.0` | `f7e8d56cb0a513562faaa4061fb17dea440aa7bd` |
| `v1.0.0` | `1e2c7cfed8fe8fa63fb0fc8dee6773444c4286f6` |

- **Tags are never moved.** To pin the content rather than the name, install by commit:
  `npm install --save-exact "github:daniel-kruger-rsa/fascia-key#1e2c7cfed8fe8fa63fb0fc8dee6773444c4286f6"`.
  Tags are not signed.
- **`build/` is committed at every tag,** and the release relies on it: a `github:` install runs no
  build step, and there is no `prepare` script. `npm run check` fails if `build/` differs from what
  `src/` compiles to, and no tag is made without it passing.
- **Each release has a page** on GitHub, so its feed tells a machine when there is a new one:
  <https://github.com/daniel-kruger-rsa/fascia-key/releases.atom>.
- **Security fixes:** see [SECURITY.md](SECURITY.md), including the feed for advisories and how long
  each major version gets fixes.

## Install

Install the release, pinned exactly:

```sh
npm install --save-exact "github:daniel-kruger-rsa/fascia-key#v1.1.0"
```

Add the config plugin to `app.json` or `app.config.js`:

```json
{
  "expo": {
    "plugins": [["@fascia/key-expo", { "faceIDPermission": "Allow $(PRODUCT_NAME) to use Face ID to sign with your passport." }]]
  }
}
```

Then make a new development build. The module is native, so it is not in Expo Go; there the import
is `null`, and the app should fall back or say that a build is needed.

**What the package adds to your app**, and nothing else:

| Platform | Adds | Why |
| --- | --- | --- |
| iOS | `NSFaceIDUsageDescription` in `Info.plist`, from the config plugin | iOS requires it before Face ID can unlock the key. The text is `faceIDPermission` if you give one, otherwise any text your app already sets, otherwise "Allow $(PRODUCT_NAME) to use Face ID to sign with your passport." |
| Android | The `USE_BIOMETRIC` permission, merged from the module's manifest | To show the fingerprint, face or PIN prompt. It is a normal permission: the member is not asked for it |
| Android | The AndroidX biometric library, 1.1.0 | The prompt itself |

No wording has been through App Store review yet. Whoever submits first, please tell us what
review accepted, and we will put it here for every host.

## Use

```ts
import FasciaKey from '@fascia/key-expo';

if (!FasciaKey) throw new Error('This build has no key module');

// Once, when the member creates their passport. Signing will need the fingerprint, face or PIN.
const { publicKey, securityLevel } = await FasciaKey.create('device', true);

// Each signature. bytes and the result are base64url without padding; the result is DER.
const der = await FasciaKey.sign('device', bytes, 'Show your membership card', 'Use your passport');
```

| Function | What it does |
| --- | --- |
| `create(which, userPresence)` | Makes the key, replacing any key in that slot, and describes it |
| `describe(which)` | The public key (a compressed point, base64url), the curve, and where the key actually is |
| `exists(which)` | Whether that key is on this phone |
| `delete(which)` | Deletes the key; nothing happens if there is none |
| `sign(which, data, reason, title?)` | ECDSA over SHA-256 of `data`; may show the unlock prompt |

**Which key.** `device` is the passport's own key. `agent` and `agent:<slot>` hold the keys of
communities whose custodian uses this phone, one slot each (`<slot>` is 8 to 32 characters of `a-z`
and `0-9`, chosen by the app). A host that does not offer custodianship uses `device` only.

**The prompt.** One unlock covers 300 seconds, so a run of signatures prompts once. On Android,
`title` is the prompt's title and `reason` its subtitle; if `title` is left out, it is "Use your
passport" for `device` and "Use the community's key" for the others. On iOS, `reason` is the text
under the app's name and `title` is not shown.

**Signatures** leave as DER. `@fascia/passport-core` converts them to raw `r||s` with a low `s`
before they go into a presentation.

## Where the key is

`describe` reads this from the key itself, not from what was asked for.

| `securityLevel` | Meaning |
| --- | --- |
| `strongbox` | Android StrongBox, a separate secure chip |
| `tee` | Android's trusted execution environment, on the main processor |
| `hardware` | Android before API 31, on a phone with StrongBox: in one of the two, and Android does not say which |
| `secure-enclave` | The iPhone's Secure Enclave |
| `software` | Not in secure hardware: an iOS simulator, or a phone without any |

`create` asks for StrongBox where the phone has it, and falls back to the TEE where StrongBox refuses
the key. Neither case is a failure. A host that describes the key to members should use
`securityLevel`, for example "held in hardware, not in StrongBox on this phone".

## When it fails

Every failure has a code, the same on Android and iOS, so a screen can say something different for
each. A fingerprint or face is never required: the phone's PIN, pattern or passcode always unlocks
the key, so a phone with no fingerprint enrolled still signs.

| Code | When | What the member can do |
| --- | --- | --- |
| `unlock_cancelled` | The member or the system closed the unlock prompt | Try again |
| `unlock_locked_out` | Too many failed attempts | Wait, or unlock the phone with its PIN first |
| `unlock_unavailable` | The prompt could not be shown: the app was not in the foreground, or the hardware was busy | Try again with the app open |
| `unlock_failed` | The unlock did not succeed for another reason | Try again |
| `no_device_lock` | The phone has no screen lock, at `create` or when signing | Set a PIN, pattern or password |
| `key_invalidated` | Android: the phone no longer allows the key, as after the screen lock is removed | Make a new key and restore the passport through a steward |
| `no_key` | No key in that slot. On iOS also after the passcode is removed, which deletes the key | Restore the passport through a steward |
| `unknown_key` | `which` is not `device`, `agent` or `agent:<slot>` | A bug in the app |
| `sign_failed` | Anything else when signing; the message says what | Report it |
| `key_failed` | iOS, at `create` or `describe`: the Keychain refused | Report it |

**What unlocks the key, and for how long.** One unlock covers 300 seconds, so a run of signatures
prompts once. Unlocking the phone itself counts as that unlock: on Android, any screen unlock; on
iOS, a Face ID or Touch ID unlock of the phone. A signature within 300 seconds of either shows no
prompt. In words for members: whoever can unlock your phone can sign with your passport, and for
five minutes after the phone is unlocked, signing needs no second step. A host cannot ask for a
fingerprint or face only, or for a fresh prompt inside the 300 seconds. Both are deliberate: a member
without a usable fingerprint must still be able to sign, and every key's rules are fixed when it is
made, so one key cannot follow two policies.

**A biometric change does not invalidate the key.** Enrolling a new fingerprint or face leaves it
working on both platforms.

## What it does not do

- **It does not share keys between apps.** Each key belongs to the app that made it. A member with
  two Fascia host apps on one phone has two devices of one passport, each with its own key.
- **It does not back keys up.** A key never leaves the phone. A member who loses the phone restores
  the passport through a steward, keeping the same passport number.
- **It does not encrypt.** It only makes keys and signs, which matters for export declarations.
  Sealing envelopes is done in JavaScript by `@fascia/passport-core`.
- **Uninstalling does not revoke anything.** A steward revokes the key if the member asks, and
  otherwise the member's card for it lapses at its expiry.
  - **Android** deletes the app's keys with the app. A reinstalled app has no key.
  - **iOS** keeps Keychain items after an app is deleted. A reinstall of the same app, from the same
    developer team, should find the old key with `exists` and sign with it. This is Apple's current
    behaviour, not a promise Apple makes, and it has not been tested with this module yet.
  - **`create` replaces any key already in the slot.** A host that wants a reinstall to keep the
    passport calls `exists` first, and compares `describe`'s public key with the one it recorded.
