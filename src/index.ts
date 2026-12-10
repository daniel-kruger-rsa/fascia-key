// The Fascia passport key in the phone's secure hardware: an EC P-256 key in the Android Keystore
// (StrongBox where the phone has one, the TEE otherwise) or the iOS Secure Enclave. The private key
// never leaves the hardware and never reaches JavaScript. Signing needs the fingerprint, face or
// device PIN, and one unlock covers 300 seconds.
//
// Bytes cross as base64url without padding. Public keys leave as compressed points (33 bytes);
// signatures leave as DER, which @fascia/passport-core converts to raw r||s with a low s.
import { NativeModule, requireOptionalNativeModule } from 'expo';

export type KeyDescription = {
  curve: 'P-256';
  // The compressed P-256 public key, base64url without padding.
  publicKey: string;
  // False only for a software key: an iOS simulator, or a phone without secure hardware.
  hardware: boolean;
  securityLevel: 'strongbox' | 'tee' | 'secure-enclave' | 'software';
  // Whether signing needs the fingerprint, face or PIN. Android always reports it; iOS only from create.
  userPresence?: boolean;
};

// Which key. Each is its own entry in the Keystore or Keychain, private to the app that made it.
//   device         the passport's own key
//   agent          a community's key, held by its custodian (the first, single slot)
//   agent:<slot>   one community's key each, so a custodian can hold several; <slot> is 8 to 32
//                  characters of a-z and 0-9, chosen by the app
export type AgentSlot = 'agent' | `agent:${string}`;
export type WhichKey = 'device' | AgentSlot;

declare class FasciaKeyNative extends NativeModule {
  create(which: WhichKey, userPresence: boolean): Promise<KeyDescription>;
  describe(which: WhichKey): Promise<KeyDescription>;
  exists(which: WhichKey): Promise<boolean>;
  delete(which: WhichKey): Promise<void>;
  sign(which: WhichKey, data: string, reason: string, title: string): Promise<string>;
}

export type FasciaKey = {
  // Makes the key, replacing any key already in that slot. userPresence: signing needs the
  // fingerprint, face or PIN; it fails with no_device_lock where the phone has no screen lock.
  create(which: WhichKey, userPresence: boolean): Promise<KeyDescription>;
  // The key's public half and where it lives. Fails with no_key if there is none.
  describe(which: WhichKey): Promise<KeyDescription>;
  exists(which: WhichKey): Promise<boolean>;
  // Deletes the key. Nothing happens if there is none.
  delete(which: WhichKey): Promise<void>;
  // Signs base64url bytes with ECDSA over SHA-256; returns a DER signature, base64url. May show the
  // unlock prompt: reason is its subtitle on Android and its text on iOS; title is Android's title
  // (iOS shows the app's name). Fails with unlock_cancelled if the member cancels.
  sign(which: WhichKey, data: string, reason: string, title?: string): Promise<string>;
};

// The prompt titles used when the app gives none.
export const DEFAULT_TITLES = { device: 'Use your passport', agent: 'Use the community’s key' } as const;

const native = requireOptionalNativeModule<FasciaKeyNative>('FasciaKey');

// Null in Expo Go and on the web, which carry no native key module.
const FasciaKey: FasciaKey | null = native && {
  create: (which, userPresence) => native.create(which, userPresence),
  describe: (which) => native.describe(which),
  exists: (which) => native.exists(which),
  delete: (which) => native.delete(which),
  sign: (which, data, reason, title) => native.sign(which, data, reason, title ?? (which === 'device' ? DEFAULT_TITLES.device : DEFAULT_TITLES.agent)),
};

export default FasciaKey;
