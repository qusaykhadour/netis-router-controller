const assert = require('node:assert/strict');
const fs = require('node:fs');
const { test } = require('node:test');
const {
  DRAFT_PATH,
  EXPECTED_DOCUMENTED_LABELS,
  EXPECTED_PERMISSIONS,
  GENERATED_MANIFEST_PATHS,
  documentedPermissionLabels,
  normalizeXml,
  parseManifest,
} = require('./play-permissions.cjs');

test('Play Release merged manifest pair is present, well-formed and consistent', () => {
  const draft = fs.readFileSync(DRAFT_PATH, 'utf8');
  const manifests = GENERATED_MANIFEST_PATHS.map((manifestPath, index) => {
    assert.ok(fs.existsSync(manifestPath), `missing required Play Release manifest ${index + 1}: ${manifestPath}`);
    return parseManifest(fs.readFileSync(manifestPath, 'utf8'), `Play Release manifest ${index + 1}`);
  });

  for (const [index, manifest] of manifests.entries()) {
    assert.equal(manifest.packageName, 'com.qusay.netiscontroller', `manifest ${index + 1} package drifted`);
    assert.equal(manifest.minSdk, '26', `manifest ${index + 1} minSdk drifted`);
    assert.equal(manifest.targetSdk, '36', `manifest ${index + 1} targetSdk drifted`);
    assert.deepEqual([...new Set(manifest.permissions)].sort(), [...EXPECTED_PERMISSIONS].sort(), `manifest ${index + 1} permission set drifted`);
    assert.equal(manifest.permissions.length, EXPECTED_PERMISSIONS.length, `manifest ${index + 1} has duplicate permission entries`);
    assert.deepEqual(manifest.declaredPermissions, [{
      name: 'com.qusay.netiscontroller.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
      protectionLevel: 'signature',
    }], `manifest ${index + 1} signature declaration drifted`);
  }

  assert.equal(normalizeXml(manifests[0].raw), normalizeXml(manifests[1].raw), 'the two Play Release manifest paths disagree');
  const documented = documentedPermissionLabels(draft);
  assert.deepEqual([...new Set(documented)].sort(), [...EXPECTED_DOCUMENTED_LABELS].sort(), 'generated permissions disagree with documented rows');
});
