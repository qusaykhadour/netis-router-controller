const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');

function demo(language) {
  const nodes = new Map();
  const handlers = {};
  function node(selector) {
    if (!nodes.has(selector)) nodes.set(selector, {
      dataset: {}, querySelector: () => ({ textContent: 'Screen' }),
      getAttribute: () => 'M0 0', contains: () => false, setAttribute() {}, focus() {}, addEventListener() {},
    });
    return nodes.get(selector);
  }
  const runtime = vm.createContext({
    document: {
      documentElement: node('html'), querySelector: node, querySelectorAll: () => [],
      addEventListener: (event, callback) => { handlers[event] = callback; },
    },
    navigator: { language }, matchMedia: () => ({ matches: false, addEventListener() {} }),
    setInterval() {}, setTimeout() {}, clearTimeout() {},
  });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '../docs/app.js'), 'utf8'), runtime);
  return {
    go: page => vm.runInContext(`go(${JSON.stringify(page)})`, runtime),
    click: act => handlers.click({ target: { closest: () => ({ dataset: { act } }) } }),
    screen: () => node('#screen').innerHTML,
    page: () => node('#screen').dataset.page,
  };
}

for (const language of ['en', 'ar']) {
  test(`${language}: in-field fingerprint fills only the demo, then explicit sign-in navigates`, () => {
    const app = demo(language);
    app.go('login');
    assert.match(app.screen(), /class="demo-password"[^>]*data-act="fingerprint"/);
    assert.match(app.screen(), /data-act="signin" disabled/);
    assert.doesNotMatch(app.screen(), /••••/);
    app.click('signin');
    assert.equal(app.page(), 'login');
    app.click('fingerprint');
    assert.equal(app.page(), 'login');
    assert.match(app.screen(), /••••/);
    assert.doesNotMatch(app.screen(), /data-act="signin" disabled/);
    app.click('signin');
    assert.equal(app.page(), 'home');
    app.go('login');
    assert.doesNotMatch(app.screen(), /••••/);
  });
}
