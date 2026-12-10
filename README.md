# @fascia/key-expo

The Fascia passport key in the phone's secure hardware, as an Expo module. It makes an EC P-256 key in
the Android Keystore (StrongBox where the phone has one, the TEE otherwise) or the iOS Secure
Enclave, and signs with it. The private key never leaves the hardware and never reaches JavaScript.

A host app that carries the Fascia passport uses it with
[`@fascia/passport-core`](https://github.com/daniel-kruger-rsa/fascia-identity): the core makes the
passport, its key card and its presentations; this module holds the key they are signed with.

Licence: [Apache-2.0](LICENSE). Security reports: [SECURITY.md](SECURITY.md).

## Which version for which Expo SDK

Pin an exact version. A change to the module's native interface is a major version, so it never
arrives inside a version you have already pinned.

| Module | Expo SDK | React Native | Android | iOS |
| --- | --- | --- | --- | --- |
| 1.0.0 | 57 | 0.86 | Tested on hardware (StrongBox and TEE), in use since 9 December 2026 | Written, not yet tested on an iPhone |

A row is added for each release and each Expo SDK it is tested with. An SDK not in the table is not
supported yet, even if the module happens to build.

## Install

Install the release tag, pinned exactly:

```sh
npm install --save-exact "github:daniel-kruger-rsa/fascia-key#v1.0.0"
```

Add the config plugin to `app.json` or `app.config.js`. It declares why the app uses Face ID, which
iOS requires before Face ID can unlock the key:

```json
{
  "expo": {
    "plugins": [["@fascia/key-expo", { "faceIDPermission": "Allow $(PRODUCT_NAME) to use Face ID to sign with your passport." }]]
  }
}
```

Then make a new development build. The module is native, so it is not in Expo Go; there the import
is `null`, and the app should fall back or say that a build is needed.

Android needs nothing more: the module adds the `USE_BIOMETRIC` permission and the AndroidX
biometric library itself.

## Use

```ts
import FasciaKey from '@fascia/key-expo';

if (!FasciaKey) throw new Error('This build has no key module');

// Once, when the member creates their passport. Signing will need the fingerprint, face or PIN.
const { publicKey, securityLevel } = await FasciaKey.create('device', true);

// Each signature. bytes and the result are base64url without padding; the result is DER.
const der = await FasciaKey.sign('device', bytes, 'Show your membership card', 'Use your passport');
```

| Function | What it does | Fails with |
| --- | --- | --- |
| `create(which, userPresence)` | Makes the key, replacing any key in that slot, and describes it | `no_device_lock` where signing needs presence and the phone has no screen lock |
| `describe(which)` | The public key (a compressed point, base64url), the curve, and where the key lives | `no_key` |
| `exists(which)` | Whether that key is on this phone | |
| `delete(which)` | Deletes the key; nothing happens if there is none | |
| `sign(which, data, reason, title?)` | ECDSA over SHA-256 of `data`; may show the unlock prompt | `no_key`, `unlock_cancelled`, `sign_failed` |

Every function also fails with `unknown_key` if `which` is not one of the keys below.

**Which key.** `device` is the passport's own key. `agent` and `agent:<slot>` hold the keys of
communities whose custodian uses this phone, one slot each (`<slot>` is 8 to 32 characters of `a-z`
and `0-9`, chosen by the app). A host that does not offer custodianship uses `device` only.

**The prompt.** One unlock covers 300 seconds, so a run of signatures prompts once. On Android,
`title` is the prompt's title and `reason` its subtitle; if `title` is left out, it is "Use your
passport" for `device` and "Use the community's key" for the others. On iOS, `reason` is the text
under the app's name and `title` is not shown.

**Signatures** leave as DER. `@fascia/passport-core` converts them to raw `r||s` with a low `s`
before they go into a presentation.

## What it does not do

- **It does not share keys between apps.** Each key belongs to the app that made it. A member with
  two Fascia host apps on one phone has two devices of one passport, each with its own key.
- **It does not back keys up.** A key never leaves the phone. A member who loses the phone restores
  the passport through a steward, keeping the same passport number.
- **It does not encrypt.** It only makes keys and signs, which matters for export declarations.
  Sealing envelopes is done in JavaScript by `@fascia/passport-core`.

## Fixes

Fascia owns the module and ships its fixes. Each fix is announced as a security advisory on this
repository when it concerns security, naming the versions affected and saying whether it needs a new
store release (a native change) or only a JavaScript update. See [SECURITY.md](SECURITY.md) and
[CHANGELOG.md](CHANGELOG.md).
