// The Fascia passport key in the phone's secure hardware: an EC P-256 key in the Android Keystore
// (StrongBox where the phone has one, the TEE otherwise) or the iOS Secure Enclave. The private key
// never leaves the hardware and never reaches JavaScript. Signing needs the fingerprint, face or
// device PIN, and one unlock covers 300 seconds.
//
// Bytes cross as base64url without padding. Public keys leave as compressed points (33 bytes);
// signatures leave as DER, which @fascia/passport-core converts to raw r||s with a low s.
import { requireOptionalNativeModule } from 'expo';
// The prompt titles used when the app gives none.
export const DEFAULT_TITLES = { device: 'Use your passport', agent: 'Use the community’s key' };
const native = requireOptionalNativeModule('FasciaKey');
// Null in Expo Go and on the web, which carry no native key module.
const FasciaKey = native && {
    create: (which, userPresence) => native.create(which, userPresence),
    describe: (which) => native.describe(which),
    exists: (which) => native.exists(which),
    delete: (which) => native.delete(which),
    sign: (which, data, reason, title) => native.sign(which, data, reason, title ?? (which === 'device' ? DEFAULT_TITLES.device : DEFAULT_TITLES.agent)),
};
export default FasciaKey;
