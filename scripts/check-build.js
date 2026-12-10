// Fails if build/ is not what src/ compiles to. A github: install runs no build step, so the
// release relies on build/ being committed and current at every tag.
const { execSync } = require('child_process');
const fs = require('fs');
const os = require('os');
const path = require('path');
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'key-build-'));
execSync(`npx tsc --outDir "${out}"`, { stdio: 'inherit' });
const stale = [];
for (const f of fs.readdirSync(out)) {
  const want = fs.readFileSync(path.join(out, f), 'utf8').replace(/\r\n/g, '\n');
  const have = fs.existsSync(path.join('build', f)) ? fs.readFileSync(path.join('build', f), 'utf8').replace(/\r\n/g, '\n') : null;
  if (want !== have) stale.push(f);
}
fs.rmSync(out, { recursive: true, force: true });
if (stale.length) {
  console.error(`build/ is out of date: ${stale.join(', ')}. Run npm run build and commit build/.`);
  process.exit(1);
}
console.log('build/ matches src/.');
