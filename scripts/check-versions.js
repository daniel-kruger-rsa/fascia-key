// Fails if the version differs between package.json, the Android build and the podspec, or if the
// README's Expo SDK table and the changelog have no entry for it.
const fs = require('fs');
const v = require('../package.json').version;
const problems = [];
if (!fs.readFileSync('android/build.gradle', 'utf8').includes(`version = '${v}'`)) problems.push('android/build.gradle');
if (!fs.readFileSync('ios/FasciaKey.podspec', 'utf8').includes(`'${v}'`)) problems.push('ios/FasciaKey.podspec');
if (!fs.readFileSync('README.md', 'utf8').includes(`| ${v} |`)) problems.push('README.md table');
if (!fs.readFileSync('CHANGELOG.md', 'utf8').includes(`## ${v} `)) problems.push('CHANGELOG.md');
if (problems.length) {
  console.error(`Version ${v} is missing from: ${problems.join(', ')}`);
  process.exit(1);
}
console.log(`Version ${v} is consistent.`);
