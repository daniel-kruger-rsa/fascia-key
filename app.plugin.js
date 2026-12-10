// Expo config plugin: declares why the app uses Face ID, which iOS requires before Face ID can
// unlock the key. Without it, signing on a Face ID iPhone fails.
//   plugins: [['@fascia/key-expo', { faceIDPermission: 'Allow $(PRODUCT_NAME) to use Face ID to sign with your passport.' }]]
const { withInfoPlist } = require('expo/config-plugins');

const DEFAULT = 'Allow $(PRODUCT_NAME) to use Face ID to sign with your passport.';

module.exports = function withFasciaKey(config, { faceIDPermission } = {}) {
  return withInfoPlist(config, (c) => {
    c.modResults.NSFaceIDUsageDescription = faceIDPermission ?? c.modResults.NSFaceIDUsageDescription ?? DEFAULT;
    return c;
  });
};
