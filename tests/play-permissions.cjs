const path = require('node:path');

const SOURCE_MANIFEST_PATH = path.resolve(__dirname, '../app/src/main/AndroidManifest.xml');
const DRAFT_PATH = path.resolve(__dirname, '../docs/PLAY_DATA_SAFETY.md');
const GENERATED_MANIFEST_PATHS = [
  path.resolve(__dirname, '../app/build/intermediates/merged_manifest/playRelease/processPlayReleaseMainManifest/AndroidManifest.xml'),
  path.resolve(__dirname, '../app/build/intermediates/merged_manifests/playRelease/processPlayReleaseManifest/AndroidManifest.xml'),
];

const SOURCE_PERMISSIONS = [
  'android.permission.INTERNET',
  'android.permission.ACCESS_NETWORK_STATE',
  'android.permission.POST_NOTIFICATIONS',
  'android.permission.RECEIVE_BOOT_COMPLETED',
  'android.permission.USE_BIOMETRIC',
];

const GENERATED_ADDITIONS = [
  'android.permission.USE_FINGERPRINT',
  'android.permission.WAKE_LOCK',
  'android.permission.FOREGROUND_SERVICE',
  'com.qusay.netiscontroller.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
];

const EXPECTED_PERMISSIONS = [...SOURCE_PERMISSIONS, ...GENERATED_ADDITIONS];
const permissionLabel = permission => permission.startsWith('android.permission.')
  ? permission.slice('android.permission.'.length)
  : permission;
const EXPECTED_DOCUMENTED_LABELS = EXPECTED_PERMISSIONS.map(permissionLabel);

function attribute(attributes, name) {
  return attributes.match(new RegExp(`(?:^|\\s)${name}="([^"]*)"`))?.[1];
}

function parseManifest(xml, label) {
  if (typeof xml !== 'string' || xml.trim() === '') throw new Error(`${label}: manifest is empty`);
  const commentless = xml.replace(/<!--[\s\S]*?-->/g, '');
  if (/<!--|-->/.test(commentless)) throw new Error(`${label}: unterminated XML comment`);

  const tokens = [...commentless.matchAll(/<[^>]*>/g)].map(match => match[0]);
  const remainder = commentless.replace(/<[^>]*>/g, '').trim();
  if (remainder) throw new Error(`${label}: text or malformed markup outside XML tags`);

  const stack = [];
  let rootCount = 0;
  for (const token of tokens) {
    if (token.startsWith('<?') || token.startsWith('<!')) continue;
    if ((token.match(/"/g) || []).length % 2 !== 0 || (token.match(/'/g) || []).length % 2 !== 0) {
      throw new Error(`${label}: unbalanced attribute quotes in ${token}`);
    }
    const parsed = token.match(/^<\s*(\/?)([A-Za-z_][\w:.-]*)([^>]*)>$/);
    if (!parsed) throw new Error(`${label}: malformed XML tag ${token}`);
    const [, closing, name] = parsed;
    const selfClosing = /\/\s*>$/.test(token);
    if (closing) {
      if (selfClosing || stack.pop() !== name) throw new Error(`${label}: mismatched closing tag ${name}`);
    } else if (!selfClosing) {
      stack.push(name);
      if (name === 'manifest') rootCount += 1;
    } else if (name === 'manifest') {
      rootCount += 1;
    }
  }
  if (stack.length || rootCount !== 1) throw new Error(`${label}: XML element structure is invalid`);

  const root = commentless.match(/<manifest\b([^>]*)>/);
  if (!root) throw new Error(`${label}: manifest root is missing`);
  const sdk = commentless.match(/<uses-sdk\b([^>]*)\/>/);
  const permissions = [...commentless.matchAll(/<uses-permission\b([^>]*)\/>/g)]
    .filter(match => attribute(match[1], 'tools:node') !== 'remove')
    .map(match => attribute(match[1], 'android:name'));
  const declaredPermissions = [...commentless.matchAll(/<permission\b([^>]*)\/>/g)]
    .map(match => ({
      name: attribute(match[1], 'android:name'),
      protectionLevel: attribute(match[1], 'android:protectionLevel'),
    }));
  return {
    packageName: attribute(root[1], 'package'),
    minSdk: sdk ? attribute(sdk[1], 'android:minSdkVersion') : undefined,
    targetSdk: sdk ? attribute(sdk[1], 'android:targetSdkVersion') : undefined,
    permissions,
    declaredPermissions,
    raw: xml,
  };
}

function normalizeXml(xml) {
  return xml.replace(/\s+/g, ' ').trim();
}

function documentedPermissionLabels(draft) {
  const start = draft.indexOf('## Permissions justification');
  if (start < 0) throw new Error('Play data-safety draft: permissions section is missing');
  const nextHeading = draft.indexOf('\n## ', start + 1);
  const section = draft.slice(start, nextHeading < 0 ? draft.length : nextHeading);
  return [...section.matchAll(/^\| ([^|]*) \|/gm)]
    .flatMap(match => [...match[1].matchAll(/`([^`]+)`/g)].map(permission => permission[1]));
}

module.exports = {
  DRAFT_PATH,
  EXPECTED_DOCUMENTED_LABELS,
  EXPECTED_PERMISSIONS,
  GENERATED_ADDITIONS,
  GENERATED_MANIFEST_PATHS,
  SOURCE_MANIFEST_PATH,
  SOURCE_PERMISSIONS,
  normalizeXml,
  documentedPermissionLabels,
  parseManifest,
  permissionLabel,
};
