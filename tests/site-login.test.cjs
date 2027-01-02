const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { test } = require('node:test');
const {
  DRAFT_PATH,
  EXPECTED_DOCUMENTED_LABELS,
  GENERATED_ADDITIONS,
  SOURCE_MANIFEST_PATH,
  SOURCE_PERMISSIONS,
  documentedPermissionLabels,
  parseManifest,
  permissionLabel,
} = require('./play-permissions.cjs');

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
    eval: code => vm.runInContext(code, runtime),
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

  test(`${language}: escapeHtml and template helpers neutralize XSS payloads without breaking bilingual rendering`, () => {
    const app = demo(language);
    const scriptPayload = `<script>alert("xss" & 'ar')</script>`;
    const escapedPayload = '&lt;script&gt;alert(&quot;xss&quot; &amp; &#39;ar&#39;)&lt;/script&gt;';
    const attrPayload = `" onclick="alert('xss')" data-x="1`;
    const escapedAttr = '&quot; onclick=&quot;alert(&#39;xss&#39;)&quot; data-x=&quot;1';

    assert.equal(app.eval(`escapeHtml(${JSON.stringify(scriptPayload)})`), escapedPayload);
    assert.equal(app.eval('escapeHtml(null)'), '');
    assert.equal(app.eval('escapeHtml(undefined)'), '');
    assert.equal(app.eval('escapeHtml(42)'), '42');
    assert.equal(app.eval('escapeHtml("شبكتي · Pulse Home")'), 'شبكتي · Pulse Home');

    const fragments = [
      app.eval(`row(${JSON.stringify(attrPayload)}, 'wifi', ${JSON.stringify(scriptPayload)}, ${JSON.stringify(scriptPayload)})`),
      app.eval(`pair(${JSON.stringify(scriptPayload)}, ${JSON.stringify(attrPayload)})`),
      app.eval(`toggle(${JSON.stringify(attrPayload)}, ${JSON.stringify(scriptPayload)}, true)`),
      app.eval(`select(${JSON.stringify(attrPayload)}, ${JSON.stringify(scriptPayload)}, [${JSON.stringify(scriptPayload)}], 0)`),
      app.eval(`button(${JSON.stringify(attrPayload)}, ${JSON.stringify(scriptPayload)}, true, 'ban')`),
      app.eval(`confirmButtons(${JSON.stringify(attrPayload)}, ${JSON.stringify(scriptPayload)})`),
      app.eval(`header('wifi', ${JSON.stringify(scriptPayload)}, ${JSON.stringify(attrPayload)})`),
      app.eval(`quick(${JSON.stringify(attrPayload)}, 'wifi', ${JSON.stringify(scriptPayload)})`),
      app.eval(`developerLink(['github', 'javascript:alert(1)', ${JSON.stringify(scriptPayload)}, ${JSON.stringify(scriptPayload)}], true)`),
    ];

    for (const html of fragments) {
      assert.doesNotMatch(html, /<script/i);
      assert.doesNotMatch(html, /javascript:/i);
      assert.doesNotMatch(html, /" onclick="/);
      assert.ok(html.includes(escapedPayload), `expected escaped script payload in: ${html}`);
    }

    assert.ok(fragments[0].includes(`data-go="${escapedAttr}"`));
    assert.ok(fragments[8].includes('href="#"'));

    const protoIcon = app.eval(`icon('__proto__', '"><script>alert(1)</script>')`);
    assert.doesNotMatch(protoIcon, /<script/i);
    assert.match(protoIcon, /<path d=""\/>/);
  });

  test(`${language}: dynamic SSID and device payloads stay escaped across rendered screens`, () => {
    const app = demo(language);
    const pages = ['home', 'login', 'network', 'wifi', 'review', 'lan', 'wan', 'devices', 'device', 'block', 'apps', 'usage', 'limits', 'tools', 'info', 'system', 'reboot'];
    for (const page of pages) {
      app.go(page);
      const html = app.screen();
      assert.ok(html.length > 0, `expected non-empty HTML for ${page}`);
      assert.doesNotMatch(html, /\bundefined\b|\bNaN\b/);
    }

    app.go('home');
    assert.match(app.screen(), language === 'ar' ? /شبكتي/ : /My network/);
    app.go('device');
    assert.match(app.screen(), /<button class="ph-btn alt" data-act="block"><svg class="icon "/);

    const injectedSsid = `<script>alert("ssid")</script> 'شبكة' & "2.4G"`;
    const escapedSsid = '&lt;script&gt;alert(&quot;ssid&quot;)&lt;/script&gt; &#39;شبكة&#39; &amp; &quot;2.4G&quot;';
    const injectedDevice = `<img src=x onerror="alert('dev')"> 'جهاز' & "1"`;
    const escapedDevice = '&lt;img src=x onerror=&quot;alert(&#39;dev&#39;)&quot;&gt; &#39;جهاز&#39; &amp; &quot;1&quot;';

    app.eval(`names[0] = ${JSON.stringify(injectedSsid)}; clients[0][0] = ${JSON.stringify(injectedDevice)};`);

    for (const page of ['network', 'wifi', 'review']) {
      app.go(page);
      const html = app.screen();
      assert.doesNotMatch(html, /<script/i);
      assert.ok(html.includes(escapedSsid), `expected escaped SSID on ${page}`);
    }

    for (const page of ['devices', 'device', 'block']) {
      app.go(page);
      const html = app.screen();
      assert.doesNotMatch(html, /<img[^>]*onerror=/i);
      assert.ok(html.includes(escapedDevice), `expected escaped device name on ${page}`);
    }
  });
}

const readProjectFile = file => fs.readFileSync(path.join(__dirname, '..', file), 'utf8');

test('the footer and README link to the bilingual privacy policy', () => {
  const footer = readProjectFile('docs/index.html').match(/<footer\b[^>]*>([\s\S]*?)<\/footer>/)[1];
  assert.match(footer, /<a\b[^>]*href="privacy\.html"[^>]*data-ar="سياسة الخصوصية"[^>]*>Privacy policy<\/a>/i);
  const readme = readProjectFile('README.md');
  assert.ok(readme.includes('[سياسة الخصوصية · Privacy policy](https://qusaykhadour.github.io/netis-router-controller/privacy.html)'));
});

test('Android About uses the published project path and exact bilingual privacy labels', () => {
  const url = 'https://qusaykhadour.github.io/netis-router-controller/privacy.html';
  const links = readProjectFile('app/src/main/java/com/qusay/netiscontroller/ui/components/DeveloperSocialLinks.kt');
  assert.ok(links.includes(`"${url}"`));
  assert.ok(readProjectFile('README.md').includes(`](${url})`));
  for (const [dir, label] of [['values', 'Privacy Policy'], ['values-ar', 'سياسة الخصوصية']]) {
    const xml = readProjectFile(`app/src/main/res/${dir}/access.xml`);
    assert.equal(xml.match(/<string name="settings_privacy_policy">([^<]+)<\/string>/)?.[1], label);
  }
});

test('the privacy link follows a manual language change on the demo', () => {
  const app = demo('ar');
  assert.equal(app.eval("$('#privacy-link').href"), 'privacy.html?lang=ar');
  app.click('lang');
  assert.equal(app.eval("$('#privacy-link').href"), 'privacy.html?lang=en');
});

test('privacy uses the same strict CSP as the demo and only local assets, no inline code', () => {
  const html = readProjectFile('docs/privacy.html');
  const csp = /<meta http-equiv="Content-Security-Policy" content="([^"]+)">/g;
  const expected = readProjectFile('docs/index.html').match(csp);
  assert.equal(expected?.length, 1);
  assert.match(expected[0], /default-src 'self'; connect-src 'none'; form-action 'none'; object-src 'none'; base-uri 'none'"/);
  assert.deepEqual(html.match(csp), expected);
  assert.doesNotMatch(html, /unsafe-inline|<style\b|\s(?:style|on\w+)\s*=|javascript:/i);
  assert.deepEqual(html.match(/<script\b[^>]*>[\s\S]*?<\/script>/gi), ['<script src="privacy.js" defer></script>']);
  assert.doesNotMatch(html, /<(?:script|img|link|iframe)\b[^>]*\b(?:src|href)=["'](?:https?:)?\/\//i);
  assert.match(html, /<link rel="stylesheet" href="site\.css/);
});

test('both policy texts, effective date and developer contact are readable without JavaScript', () => {
  const html = readProjectFile('docs/privacy.html');
  for (const [lang, dir, title] of [['en', 'ltr', 'Privacy policy'], ['ar', 'rtl', 'سياسة الخصوصية']]) {
    const article = html.match(new RegExp(`<article id="${lang}" lang="${lang}" dir="${dir}">([\\s\\S]*?)</article>`))?.[1];
    assert.ok(article?.includes(`<h1>${title}</h1>`));
    for (const term of ['2026-12-31', 'https://github.com/qusaykhadour"', 'https://speed.cloudflare.com/',
      'https://api.github.com/repos/qusaykhadour/netis-router-controller/releases/latest',
      'Google Play', 'StaticHostPolicy', 'Room', 'DataStore', 'AndroidKeyStore', 'AES-256-GCM', '65 MiB']) {
      assert.ok(article.includes(term), `${lang} policy missing ${term}`);
    }
  }
});

test('policy language and theme controls switch direction, content and accessible labels independently', () => {
  const controls = {};
  const root = { dataset: {} };
  const document = {
    documentElement: root,
    getElementById(id) {
      return controls[id] ??= { addEventListener(event, fn) { this[event] = fn; } };
    },
  };
  vm.runInNewContext(readProjectFile('docs/privacy.js'), {
    document, navigator: { language: 'en-US' }, location: { search: '?lang=ar' }, URLSearchParams,
    matchMedia: () => ({ matches: false }),
  });
  const { en, ar, language, theme } = controls;
  assert.deepEqual([root.lang, root.dir, en.hidden, ar.hidden], ['ar', 'rtl', true, false]);
  assert.equal(language.textContent, 'English');
  assert.equal(theme.textContent, 'الوضع الفاتح');
  theme.click();
  assert.equal(root.dataset.theme, 'light');
  assert.equal(theme.textContent, 'الوضع الداكن');
  language.click();
  assert.deepEqual([root.lang, root.dir, en.hidden, ar.hidden], ['en', 'ltr', false, true]);
  assert.equal(language.textContent, 'العربية');
  assert.equal(theme.textContent, 'Dark mode');
  theme.click();
  assert.equal(root.dataset.theme, 'dark');
});

// Source checks guard specific disclosures; they cannot prove translation quality,
// runtime data flows, or what external providers do with a request.
const policy = readProjectFile('docs/privacy.html');
const project = 'https://github.com/qusaykhadour/netis-router-controller';
function articleFor(lang) {
  const articles = [...policy.matchAll(/<article id="(en|ar)"[^>]*>([\s\S]*?)<\/article>/g)];
  assert.deepEqual(articles.map(match => match[1]), ['en', 'ar']);
  return articles.find(match => match[1] === lang)[2];
}

const topics = [
  ['router', [/before sign-in/i, /unencrypted HTTP/i, /cookies/i, /Wi-Fi password/i, /diagnostic/i],
    [/قبل تسجيل الدخول/, /HTTP.*دون تشفير/, /ملفات تعريف الارتباط/, /كلمة مرور الواي فاي/, /التشخيص/]],
  ['password', [/Credential Manager/, /router address/i, /WAN MAC/, /provider.*sync/i, /strong biometric/i],
    [/Credential Manager/, /عنوان الراوتر/, /WAN MAC/, /المزوّد.*يزامن/, /بيومترية قوية/]],
  ['storage', [/Room/, /DataStore/, /sync.*older than seven days/i, /backup/i, /transfer/i, /restore/i],
    [/Room/, /DataStore/, /مزامنة.*سبعة أيام/, /النسخ الاحتياطي/, /النقل/, /استعاد/]],
  ['alerts', [/off by default/i, /15 minutes/, /signed in/i, /lock screen/i, /permission/i],
    [/معطّلة افتراضياً/, /15 دقيقة/, /جلسة دخول/, /شاشة القفل/, /إذن/]],
  ['demo', [/Try Demo Mode/, /sample data/i, /memory/i, /discovery/i, /scheduled/i],
    [/جرّب الوضع التجريبي/, /بيانات تجريبية/, /الذاكرة/, /الاكتشاف/, /مجدول/]],
  ['speed', [/GO/, /Cloudflare/, /HTTPS/, /public IP/i, /headers/i, /64\.5 MiB/, /overhead/i, /repeat/i, /random/i],
    [/GO/, /Cloudflare/, /HTTPS/, /IP العام/, /ترويسات/, /64\.5 MiB/, /إضافية/, /تكرار/, /عشوائية/]],
  ['updates', [/Google Play/, /Direct APK/, /after .*sign-in/i, /24 hours/, /after logout/i, /app version/i, /browser/i],
    [/Google Play/, /APK/, /بعد تسجيل الدخول/, /24 ساعة/, /بعد تسجيل الخروج/, /إصدار التطبيق/, /متصفّح/]],
  ['exports', [/CSV/, /PDF/, /cloud/i, /uninstall/i, /destination/i],
    [/CSV/, /PDF/, /سحابي/, /إزالة التطبيق/, /الوجهة/]],
  ['deletion', [/logout does not delete/i, /clear storage/i, /vault/i, /provider/i, /router settings/i],
    [/تسجيل الخروج لا يحذف/, /مسح مساحة التخزين/, /الخزنة/, /المزوّد/, /إعدادات الراوتر/]],
  ['contact', [/Qusay Khadour/, /public/i, /never post/i, /policy changes/i],
    [/قصي خضور/, /علني/, /لا تنشر/, /تغييرات السياسة/]],
];

for (const lang of ['en', 'ar']) {
  const article = articleFor(lang);
  const text = html => html.replace(/<[^>]*>/g, '').replace(/\s+/g, ' ');
  test(`${lang}: policy dates, scope and public inquiry warning survive script failure`, () => {
    assert.doesNotMatch(article, /forget saved password|ونسيان كلمة المرور|over HTTPS on opening|عند الفتح|shares anonymized measurements|تشارك قياسات مجهولة/i);
    assert.match(text(article), /Netis Router Controller/);
    assert.match(text(article), lang === 'en' ? /no analytics, ads, tracking or developer backend/i : /تحليل.*إعلانات.*تتبّع.*المطوّر/);
    assert.deepEqual([...article.matchAll(/<time datetime="([\d-]+)">/g)].map(t => t[1]), ['2026-12-31', '2027-01-02']);
    assert.ok(article.includes(`href="${project}/issues"`));
    assert.ok(article.includes('href="index.html"'));
  });

  for (const [topic, en, ar] of topics) {
    test(`${lang}: ${topic} disclosure in static policy`, () => {
      const section = article.match(new RegExp(`<section id="${lang}-${topic}">([\\s\\S]*?)</section>`))?.[1];
      assert.ok(section, `missing ${lang}-${topic} section`);
      assert.match(section, /<h2>.+<\/h2>/);
      for (const term of lang === 'en' ? en : ar) assert.match(text(section), term, `${topic}: ${term}`);
    });
  }

  test(`${lang}: simulator and showcase distinguish Direct update behavior from Play`, () => {
    const app = demo(lang);
    app.go('system');
    assert.match(app.screen(), lang === 'en' ? /Direct APK/ : /النسخة المباشرة/);
    app.click('update-check');
    assert.match(app.screen(), /v2\.2\.0/);
    const copy = readProjectFile('docs/index.html').match(/<section id="features"[\s\S]*?<\/section>/)[0];
    assert.match(copy, lang === 'en' ? /Direct APK.*after sign-in.*Google Play/ : /النسخة المباشرة.*بعد تسجيل الدخول.*Google Play/);
  });
}

test('both translations expose matching topics, safe destinations and fallback navigation', () => {
  const hrefs = lang => [...articleFor(lang).matchAll(/href="([^"]+)"/g)].map(a => a[1]).sort();
  assert.deepEqual(hrefs('en'), hrefs('ar'));
  for (const href of hrefs('en')) assert.ok(href === 'index.html' || href.startsWith('https://'));
  const ids = [...policy.matchAll(/\sid="([^"]+)"/g)].map(m => m[1]);
  assert.equal(new Set(ids).size, ids.length);
  for (const lang of ['en', 'ar']) {
    assert.deepEqual([...articleFor(lang).matchAll(/<section id="(?:en|ar)-([a-z]+)"/g)].map(m => m[1]), topics.map(t => t[0]));
    assert.match(policy, new RegExp(`<noscript>[^]*?href="#${lang}"[^]*?</noscript>`));
  }
});

test('policy loads only expected assets and has no active data capture or network hooks', () => {
  assert.match(policy, /<meta name="referrer" content="no-referrer">/);
  assert.doesNotMatch(policy, /<(?:form|input|textarea|iframe|object|embed|video|audio|base|source)\b|\s(?:srcset|ping)=|http-equiv="refresh"/i);
  const assets = [...policy.matchAll(/<(?:img|script|link)\b[^>]*?\s(?:src|href)="([^"]+)"/gi)].map(m => m[1].split('?')[0]);
  assert.deepEqual(assets.sort(), ['assets/logo.svg', 'assets/logo.svg', 'privacy.js', 'site.css']);
  for (const asset of assets) assert.ok(fs.existsSync(path.join(__dirname, '../docs', asset)), asset);
  assert.doesNotMatch(readProjectFile('docs/site.css'), /@import|url\(\s*['"]?(?:https?:)?\/\//i);
  assert.doesNotMatch(readProjectFile('docs/privacy.js'), /innerHTML|document\.write|\beval\(|\bfetch\(|XMLHttpRequest|WebSocket|sendBeacon|localStorage|sessionStorage|document\.cookie/);
});

test('policy query accepts only language tokens, respects system theme and does not echo input', () => {
  for (const [search, language, expected] of [['?lang=en', 'ar-SY', 'en'], ['', 'ar-LB', 'ar'], ['?lang=ar', 'en', 'ar'],
    ['?lang=invalid', 'ar', 'ar'], ['?lang=%3Cimg%3E', 'en', 'en'], ['?lang=arbitrary', 'en-US', 'en']]) {
    const controls = {};
    const root = { dataset: {} };
    const document = { documentElement: root, getElementById: id => controls[id] ??= {
      hidden: true, addEventListener(event, fn) { this[event] = fn; },
    } };
    vm.runInNewContext(readProjectFile('docs/privacy.js'), {
      document, navigator: { language }, location: { search }, URLSearchParams, matchMedia: () => ({ matches: true }),
    });
    assert.deepEqual([root.lang, root.dir, root.dataset.theme], [expected, expected === 'ar' ? 'rtl' : 'ltr', 'light']);
    assert.equal(controls[expected].hidden, false);
    assert.equal(controls.language.hidden || controls.theme.hidden, false);
    assert.doesNotMatch(document.title, /<img>|arbitrary|invalid/);
    const title = document.title;
    controls.language.click();
    assert.notEqual(document.title, title);
    assert.equal(controls[expected].hidden, true);
    controls.language.click();
    assert.equal(document.title, title);
    assert.equal(root.dataset.theme, 'light');
  }
});

test('README distinguishes planned payload from wire use and scheduled Direct checks from Play', () => {
  const readme = readProjectFile('README.md');
  assert.doesNotMatch(readme, /GitHub Releases on open|فحص تلقائي عند فتح التطبيق/);
  assert.match(readme, /64\.5 MiB.*overhead/i);
  assert.match(readme, /Direct APK.*after sign-in.*after logout.*Google Play/i);
  assert.match(readme, /النسخة المباشرة.*بعد تسجيل الدخول.*بعد تسجيل الخروج.*Google Play/);
});

const accessGuide = readProjectFile('docs/PLAY_DATA_SAFETY.md').replace(/\r\n/g, '\n')
  .match(/\n## App access[^\n]*\n([\s\S]*?)(?=\n## |$)/)?.[1];
const demoControls = [
  ['access', 'login_try_demo', 'Try Demo Mode', 'جرّب الوضع التجريبي'],
  ['pulse', 'pulse_apps', 'Applications', 'التطبيقات'],
  ['strings', 'usage', 'Usage', 'الاستهلاك'],
  ['demo_metrics', 'demo_exit', 'Exit', 'إنهاء'],
  ['pulse', 'pulse_system', 'System', 'النظام'],
  ['strings', 'logout', 'Logout', 'تسجيل الخروج'],
];

test('reviewer labels match the clickable demo routes and all twelve localized XML entries', () => {
  const ui = file => readProjectFile(`app/src/main/java/com/qusay/netiscontroller/ui/${file}.kt`);
  const form = ui('screens/LoginForm');
  const home = ui('screens/HomeScreen');
  const shell = ui('screens/LoggedInScaffold');
  const demoGraph = ui('demo/DemoNavigation');
  assert.match(form, /TryDemoButton\([^\n]*onClick = onTryDemo\)/);
  assert.match(form, /onClick = onClick,[\s\S]*?stringResource\(R\.string\.login_try_demo\)/);
  assert.match(ui('screens/LoginScreen'), /onTryDemo = \{\s*if \(formVisible && !isLoggingIn && !lookup\.busy\)[\s\S]*?onTryDemo\(\)/);
  assert.match(home, /tabTitles = listOf\([^)]*R\.string\.pulse_apps,\s*R\.string\.pulse_system\)/);
  assert.match(home, /tabRoutes = listOf\([^)]*PulseRoutes\.APPS,\s*AppRoutes\.SETTINGS\)/);
  assert.match(home, /tabRoutes\.forEachIndexed \{ i, dest ->[\s\S]*?onClick = \{[^}]*open\(dest\)[\s\S]*?stringResource\(tabTitles\[i\]\)/);
  assert.match(shell, /PulseTabs\(currentRoute, ::openTab, demoParent\)/);
  assert.match(shell, /actionLabel = stringResource\(R\.string\.demo_exit\),\s*onAction = onExitDemo/);
  assert.match(shell, /demoDestinations\(::open,[^\n]*onExitDemo\)/);
  const route = name => demoGraph.split(`composable(${name}) {`)[1]?.split(/\n\s*composable\(/)[0] ?? '';
  assert.match(route('PulseRoutes.APPS'), /PulseLine\([^\n]*R\.string\.usage\)\) \{ open\(AppRoutes\.USAGE\) \}/);
  assert.match(route('AppRoutes.USAGE'), /DemoUsageScreen\(\)/);
  assert.match(route('AppRoutes.SETTINGS'), /Button\(onClick = exit,[^\n]*\n\s*Text\(stringResource\(R\.string\.logout\)\)/);

  const owner = accessGuide.split('### ملاحظات المالك بالعربي')[1]?.split('**Release check')[0] ?? '';
  for (const [file, key, en, ar] of demoControls) {
    for (const [dir, label] of [['values', en], ['values-ar', ar]]) {
      const xml = readProjectFile(`app/src/main/res/${dir}/${file}.xml`).replace(/<!--[\s\S]*?-->/g, '');
      const entries = [...xml.matchAll(new RegExp(`<string name="${key}">([^<]+)</string>`, 'g'))];
      assert.deepEqual(entries.map(entry => entry[1]), [label], `${dir}/${file}.xml: ${key}`);
      assert.ok(owner.includes(`\`${label}\``), `owner note missing ${label}`);
    }
  }
});

const alternatives = [...accessGuide.matchAll(/^### (.+)\n\n```text\n([^\n]+)\n```$/gm)];
test('App access recommends one alternative, not two fields or hardware clearance', () => {
  assert.equal(alternatives.length, 2);
  assert.ok([...alternatives[1][2]].length < [...alternatives[0][2]].length);
  assert.match(accessGuide, /All or some functionality is restricted/);
  assert.match(accessGuide, /choose one/i);
  assert.match(accessGuide, /internal[^.]*500[^.]*not a verified Console limit/i);
  assert.match(accessGuide, /نص واحد/);
  assert.doesNotMatch(accessGuide, /paste the two|حقلَي تعليمات/);
  assert.match(accessGuide, /hardware-only features/);
  assert.match(accessGuide, /Never supply (?:a )?personal/i);
});

for (const [i, name] of ['PRIMARY', 'FALLBACK'].entries()) {
  test(`${name} alone covers preview entry, limits, navigation and exit within budget`, () => {
    const [, heading, body] = alternatives[i];
    for (const [, , label] of demoControls) assert.ok(body.includes(label), `${name} missing ${label}`);
    assert.match(body, /[Tt]ap Try Demo Mode/);
    assert.match(body, /No credentials or router (?:are )?needed for (?:this|the) read-only preview/);
    assert.match(body, /Applications(?:, then | → )Usage[^.]*sample data/);
    assert.match(body, /[Tt]ap Exit[^.]* or [^.]*System(?: and tap | → )Logout/);
    assert.match(body, /Live management requires a compatible Netis router/);
    if (i === 0) assert.match(body, /does not run a live speed test/);
    const count = [...body].length;
    assert.ok(count <= 500, `${name}: ${count} characters`);
    assert.equal(heading, `${name} — ${count} characters`);
  });
}

// Check relationships inside the relevant section and sentence, not scattered keywords.
const disclosureChecks = [
  ['R1 discovery', 'router', [
    /automatically before sign-in[^.]*demo/i,
    /candidate endpoint can see the request and its source IP address[^.]*unintended network/i,
    /may return[^.]*WAN MAC address/i,
  ], [
    /تلقائياً قبل تسجيل الدخول[^.]*التجريبي/,
    /الوجهة المحتملة رؤية الطلب وعنوان IP المصدر[^.]*شبكة لم تقصد/,
    /قد يردّ[^.]*WAN MAC/,
  ]],
  ['R3 settings', 'router', [
    /sends the WAN MAC address to the router even for non-PPP/i,
    /send Wi-Fi network names and passwords to the router/i,
    /ISP usernames and passwords[^.]*PPP[^.]*IPv6[^.]*not shared/i,
    /Dynamic DNS[^.]*username, password and domain to the router/i,
    /unencrypted HTTP[^.]*exposes these settings/i,
    /does not create a developer account[^.]*ads or tracking/i,
  ], [
    /يرسل التطبيق عنوان WAN MAC إلى الراوتر حتى[^.]*لا تستخدم PPP/,
    /إرسال أسماء شبكات الواي فاي وكلمات مرورها إلى الراوتر/,
    /أسماء مستخدمي مزوّد الإنترنت وكلمات مرورهم[^.]*PPP[^.]*IPv6[^.]*غير مشتركة/,
    /DNS الديناميكي[^.]*اسم المستخدم وكلمة المرور واسم النطاق إلى الراوتر/,
    /HTTP من دون تشفير[^.]*يعرّض هذه الإعدادات/,
    /لا ينشئ التطبيق حساباً لدى المطوّر[^.]*الإعلانات أو التتبّع/,
  ]],
  ['R4 source and protection', 'storage', [
    /router-reported MAC addresses may include this phone[^.]*other devices/i,
    /does not use Android APIs to read the phone’s factory MAC/i,
    /matches[^.]*local IPv4[^.]*router’s ARP[^.]*MAC[^.]*lockout/i,
  ], [
    /عناوين MAC التي يبلّغ عنها الراوتر[^.]*هذا الهاتف[^.]*أجهزة أخرى/,
    /لا يستخدم التطبيق واجهات أندرويد لقراءة عنوان MAC المصنعي للهاتف/,
    /يطابق التطبيق[^.]*IPv4 المحلية[^.]*جدول ARP[^.]*MAC[^.]*فقدان الوصول/,
  ]],
  ['R4 outbound rules', 'router', [
    /rules[^.]*limits[^.]*reservations[^.]*send[^.]*MAC and IP addresses, device names and rule comments to the router/i,
    /deleting a single reservation[^.]*name[^.]*IP[^.]*MAC/i,
  ], [
    /القواعد[^.]*الحدود[^.]*الحجوزات[^.]*يرسل التطبيق[^.]*MAC وIP وأسماء الأجهزة وتعليقات القواعد إلى الراوتر/,
    /حذف حجز واحد[^.]*الاسم[^.]*IP[^.]*MAC/,
  ]],
  ['R5 lookup and save', 'password', [
    /app builds[^.]*router address[^.]*derived from the address, port and WAN MAC/i,
    /lookup request[^.]*account ID, not (?:your|the) password/i,
    /only after you choose the password manager in the app/i,
    /vault is unavailable[^.]*create request[^.]*account ID and password[^.]*before you decide/i,
    /cancelling[^.]*biometric[^.]*does not trigger/i,
    /what a provider can see and when[^.]*depend/i,
    /provider controls[^.]*retention[^.]*sync[^.]*off the device/i,
    /dismiss[^.]*does not undo[^.]*processing/i,
  ], [
    /ينشئ التطبيق[^.]*عنوان الراوتر[^.]*مشتق[^.]*العنوان والمنفذ وعنوان WAN MAC/,
    /طلب البحث[^.]*معرّف الحساب لا كلمة المرور/,
    /إلا بعد اختيارك مدير كلمات المرور داخل التطبيق/,
    /لم تتوفّر الخزنة[^.]*طلب إنشاء[^.]*معرّف الحساب وكلمة المرور[^.]*قبل أن تقرّر/,
    /إلغاء[^.]*البيومترية لا يؤدّي/,
    /ما يراه المزوّد وتوقيت ذلك[^.]*بحسب/,
    /يتحكّم المزوّد[^.]*الاحتفاظ[^.]*يزامن[^.]*خارج الجهاز/,
    /إغلاق[^.]*لا يلغي[^.]*معالجة/,
  ]],
  ['native location uncertainty', 'speed', [
    /does not read Android location or request an Android location permission/i,
    /provider-side treatment is not verified/i,
  ], [
    /لا يقرأ التطبيق موقع أندرويد ولا يطلب إذن الموقع/,
    /معالجة المزوّد من جهة الموقع غير متحقّق منها/,
  ]],
];

for (const [claim, topic, en, ar] of disclosureChecks) {
  for (const [lang, assertions] of [['en', en], ['ar', ar]]) {
    test(`${lang}: ${claim} in ${topic}`, () => {
      const section = articleFor(lang).split(`<section id="${lang}-${topic}">`)[1]?.split('</section>')[0];
      assert.ok(section, `missing ${lang}-${topic}`);
      const text = section.replace(/<!--[\s\S]*?-->|<[^>]*>/g, '').replace(/\s+/g, ' ');
      for (const check of assertions) assert.match(text, check, `${lang}-${topic}: ${check}`);
      assert.doesNotMatch(text, /not read from the Android factory|وليست عنوان MAC المصنع|reset, persistence and provider linkage are provider-dependent/i);
    });
  }
}

test('Play data-safety draft keeps unresolved owner gates explicit', () => {
  const draft = readProjectFile('docs/PLAY_DATA_SAFETY.md');
  assert.match(draft, /working owner draft|not a Console submission/i);
  assert.match(draft, /location.*hold|hold.*location/i);
  assert.match(draft, /provider confirmation[\s\S]*__down[\s\S]*__up/i);
  assert.match(draft, /90-day.*claim|claim.*90-day/i);
  assert.match(draft, /Advertising ID/i);
  assert.match(draft, /FOREGROUND_SERVICE/i);
  assert.match(draft, /all active tracks/i);
  assert.match(draft, /No (?:verified )?developer-operated request mechanism/i);
});

test('Play permission source declarations and documented rows stay deterministic without generated outputs', () => {
  const source = parseManifest(fs.readFileSync(SOURCE_MANIFEST_PATH, 'utf8'), 'source manifest');
  const sourceNames = source.permissions;
  assert.deepEqual(sourceNames, SOURCE_PERMISSIONS);
  assert.equal(new Set(sourceNames).size, sourceNames.length, 'source manifest has duplicate permissions');

  const draft = fs.readFileSync(DRAFT_PATH, 'utf8');
  const documented = documentedPermissionLabels(draft);
  assert.deepEqual([...new Set(documented)].sort(), [...EXPECTED_DOCUMENTED_LABELS].sort(), 'permission table drifted');
  assert.equal(new Set(documented).size, documented.length, 'permission table has duplicate rows');

  const sourceLabels = new Set(sourceNames.map(permissionLabel));
  const documentedSet = new Set(documented);
  const removed = [...sourceLabels].filter(permission => !documentedSet.has(permission));
  const added = [...documentedSet].filter(permission => !sourceLabels.has(permission));
  assert.deepEqual(removed, [], 'documented permission rows removed a source declaration');
  assert.deepEqual(added.sort(), GENERATED_ADDITIONS.map(permissionLabel).sort(), 'unexpected generated additions');
  assert.match(source.raw, /android:usesCleartextTraffic="true"/);
  assert.match(draft, /unencrypted HTTP/i);
});

// 2027-01-01 G1 register, not the legacy sample. Normal tests must not need
// the working audit, a network connection or any Gradle output.
const ownerGuide = readProjectFile('docs/PLAY_DATA_SAFETY.md').replace(/\r\n/g, '\n');
const playTypes = {
  Location: ['Approximate location', 'Precise location'],
  'Personal info': ['Name', 'Email address', 'User IDs', 'Address', 'Phone number', 'Race and ethnicity',
    'Political or religious beliefs', 'Sexual orientation', 'Other info'],
  'Financial info': ['User payment info', 'Purchase history', 'Credit score', 'Other financial info'],
  'Health and fitness': ['Health info', 'Fitness info'],
  Messages: ['Emails', 'SMS or MMS', 'Other in-app messages'],
  'Photos and videos': ['Photos', 'Videos'],
  'Audio files': ['Voice or sound recordings', 'Music files', 'Other audio files'],
  'Files and docs': ['Files and docs'], Calendar: ['Calendar events'], Contacts: ['Contacts'],
  'App activity': ['App interactions', 'In-app search history', 'Installed apps', 'Other user-generated content', 'Other actions'],
  'Web browsing': ['Web browsing history'],
  'App info and performance': ['Crash logs', 'Diagnostics', 'Other app performance data'],
  'Device or other IDs': ['Device or other IDs'],
};

function ownerSection(heading) {
  const parts = ownerGuide.split(`\n## ${heading}\n`);
  assert.equal(parts.length, 2, `expected one ${heading} section`);
  return parts[1].split('\n## ')[0];
}

// One simple pipe table per named section; reject merged rows and empty cells.
function ownerRows(heading, columns) {
  const lines = ownerSection(heading).split('\n').filter(line => line.startsWith('|'));
  const cells = lines.map(line => {
    assert.ok(line.endsWith('|'), line);
    const row = line.slice(1, -1).split('|').map(value => value.trim());
    assert.equal(row.length, columns.length, line);
    assert.ok(row.every(Boolean), line);
    return row;
  });
  const [header, divider, ...rows] = cells;
  assert.deepEqual(header, columns, heading);
  assert.ok(divider.every(cell => /^:?-{3,}:?$/.test(cell)), heading);
  assert.equal(new Set(rows.map(row => row[0])).size, rows.length, `duplicate key in ${heading}`);
  return rows;
}

const typeRows = () => ownerRows('Type matrix', ['ID', 'Category', 'Type', 'Collected', 'Shared', 'Choice',
  'Ephemeral', 'Collection purpose', 'Sharing purpose', 'Confidence', 'Evidence and decision']);

test('Play matrix covers each G1 name once under its original category and audit ID', () => {
  const rows = typeRows();
  assert.equal(rows.length, 38);
  assert.equal(new Set(rows.map(row => row[2])).size, 38);
  assert.equal(new Set(rows.map(row => row[1])).size, 14);
  const pairs = Object.entries(playTypes).flatMap(([category, types]) => types.map(type => [category, type]));
  assert.deepEqual(rows.map(row => row.slice(0, 3)), pairs.map((pair, i) => [String(i + 1).padStart(2, '0'), ...pair]));
});

test('Play decisions preserve all eleven sharing holds, collection exceptions and independent purposes', () => {
  // Each tuple is collection, choice, ephemeral, collection purpose, sharing purpose, confidence.
  const exceptions = {
    '01': ['Hold', 'Optional?', 'Hold', '?', '?', 'L'],
    '02': ['Hold', 'Optional?', 'Hold', '?', '?', 'L'],
    '04': ['Hold', 'Optional', 'No', 'F?', 'F?', 'L'],
    '05': ['Proposed Yes', 'Optional?', 'No', 'F', 'F?', 'M'],
    '11': ['Proposed Yes', 'Required', 'No', 'F', 'F?', 'L'],
    '26': ['Hold', 'Optional', 'No', 'F?', 'F?', 'M'],
    '29': ['Hold', 'Optional?', 'No', 'F?', 'F?', 'M'],
    '32': ['Proposed Yes', 'Optional', 'No', 'F', 'F?', 'M'],
    '33': ['Hold', 'Optional?', 'No', 'F?', 'F?', 'L'],
    '36': ['Hold', 'Optional?', 'Hold', '?', '?', 'L'],
    '38': ['Yes', 'Optional?', 'No', 'F', 'F?', 'H'],
  };
  const rows = typeRows();
  for (const [id, , type, c, s, choice, ephemeral, cp, sp, confidence, evidence] of rows) {
    assert.match(evidence, /^R(?:10|[1-9])(?:\/R(?:10|[1-9]))*: .+/, type);
    if (exceptions[id]) {
      assert.equal(s, 'Hold', type);
      assert.deepEqual([c, choice, ephemeral, cp, sp, confidence], exceptions[id], type);
    } else {
      assert.deepEqual([c, s, choice, ephemeral, cp, sp], ['No', 'No', '—', '—', '—', '—'], type);
      assert.match(confidence, /^[HM]$/, type);
    }
  }
  const counts = col => ['Yes', 'Proposed Yes', 'Hold', 'No'].map(value => rows.filter(row => row[col] === value).length);
  assert.deepEqual(counts(3), [1, 3, 7, 27]);
  assert.deepEqual(counts(4), [0, 0, 11, 27]);
  assert.doesNotMatch(ownerGuide, /No¹|No\[1\]|five rows below/i);
});

test('each of nine permission rows has its own protection, origin, caller, need, denial and Play decision', () => {
  const rows = ownerRows('Permissions justification', ['Permission', 'Protection', 'Origin', 'Caller', 'Need', 'Denial or limits', 'Declaration']);
  assert.equal(rows.length, 9);
  assert.deepEqual(rows.map(row => row[0]).sort(), EXPECTED_DOCUMENTED_LABELS.map(name => `\`${name}\``).sort());
  const origins = ['Main', 'Main + Work', 'Main', 'Main + Work', 'Main + Bio', 'Bio', 'Work', 'Work', 'Core'];
  for (const [key, level, origin, caller, need, denial, declaration] of rows) {
    const i = EXPECTED_DOCUMENTED_LABELS.indexOf(key.slice(1, -1));
    assert.equal(origin, origins[i], key);
    assert.equal(level, i === 2 ? 'Dangerous (33+)' : i === 8 ? 'Signature' : 'Normal', key);
    for (const detail of [caller, need, denial, declaration]) assert.match(detail, /[a-z]{3}/i, key);
  }
});

test('ten flow references resolve to both policy languages and distinguish timing, handoff and destinations', () => {
  const flows = ownerRows('Flow evidence', ['Route', 'Policy sections', 'What happens', 'Owner decision']);
  const anchors = ['router', 'router', 'router', 'storage', 'password', 'alerts', 'exports', 'speed', 'updates', 'demo'];
  assert.equal(flows.length, anchors.length);
  const byKey = new Map(flows.map(([key, sections, fact, decision]) => {
    const topics = sections.split(', ');
    assert.ok(topics.includes(anchors[Number(key.slice(1)) - 1]), key);
    for (const lang of ['en', 'ar']) for (const topic of topics) {
      assert.ok(articleFor(lang).includes(`id="${lang}-${topic}"`), `${key}: ${lang}-${topic}`);
    }
    return [key, `${fact} ${decision}`];
  }));
  const checks = {
    R1: [/before (?:sign-in|login)/i, /source IP/i], R2: [/HTTP/, /cookies/i, /managed|ISP/],
    R3: [/WAN MAC/, /IPv6/, /DDNS/], R4: [/ARP/, /lockout/i, /reservation/i],
    R5: [/lookup[^.]*ID[^.]*not (?:the )?password/i, /create[^.]*ID and password[^.]*before/i, /sync/i],
    R6: [/off by default/i, /live session/i, /denial[^.]*not (?:the )?checks/i],
    R7: [/CSV/, /PDF/, /local/i, /cloud/i], R8: [/__down/, /__up/, /IP/, /headers/i],
    R9: [/Direct/, /GitHub/, /Play/, /browser/i], R10: [/sample/i, /startup/i],
  };
  for (const [key, patterns] of Object.entries(checks)) {
    assert.ok(byKey.has(key), key);
    for (const pattern of patterns) assert.match(byKey.get(key), pattern, `${key}: ${pattern}`);
  }
});

test('owner answers keep release blocks independent of account, ads, review access and transport answers', () => {
  const rows = ownerRows('Form decisions', ['Decision', 'Answer', 'Confidence', 'Owner check']);
  const expected = {
    'Collect or share': 'Yes', 'All encrypted in transit': 'No', 'App-account creation': 'No',
    'Existing login': 'Hold', 'Account deletion URL': 'Not triggered', 'Other deletion requests': 'Proposed No',
    '90-day initiation': 'Unverified', 'Contains ads': 'Proposed No', 'Advertising ID': 'Proposed No',
    'SDK behavior': 'Hold', 'App access': 'Restricted', 'Release': 'NO-GO',
  };
  assert.deepEqual(Object.fromEntries(rows.map(([key, value]) => [key, value])), expected);
  const check = key => rows.find(row => row[0] === key)[3];
  assert.match(check('All encrypted in transit'), /unencrypted HTTP/i);
  assert.match(check('Account deletion URL'), /in-app/i);
  assert.match(check('Account deletion URL'), /web/i);
  assert.match(check('Advertising ID'), /AD_ID/);
  assert.match(check('SDK behavior'), /transitive/i);
  assert.match(check('App access'), /hardware/i);
  assert.match(check('Release'), /HTTP/);
  const deletion = ownerSection('Deletion boundaries');
  assert.match(deletion, /Logout[^.]*current (?:usage )?sample/i);
  assert.match(deletion, /not[^.]*saved passwords[^.]*history/i);
  assert.match(deletion, /clear storage/i);
  assert.match(deletion, /seven days[^.]*sync|sync[^.]*seven days/i);
  assert.match(deletion, /90 days/);
});

test('Play-only union, independent gates, bilingual owner actions and exact public policy path', () => {
  assert.ok(ownerGuide.includes('\nhttps://qusaykhadour.github.io/netis-router-controller/privacy.html\n'));
  const scope = ownerGuide.split('\n## ')[0];
  for (const term of ['com.qusay.netiscontroller', 'playRelease', 'package-wide', 'closed', 'open', 'production', 'internal', 'NO-GO']) {
    assert.ok(scope.includes(term), term);
  }
  const gates = ownerSection('Owner checklist').split('\n').filter(line => line.startsWith('- [ ] '));
  for (const topic of [/active tracks.*internal/i, /transitive/i, /HTTP/, /persistent.*link/i, /consent/i,
    /Cloudflare.*authorization/i, /deletion/i, /public.*contact/i, /hardware/i, /full-screen/i]) {
    assert.ok(gates.some(line => topic.test(line)), `missing open gate: ${topic}`);
  }
  for (const gate of gates) assert.match(gate, /[\u0621-\u064a]{2}/, gate);
  assert.match(ownerSection('App access / Sign-in details'), /blank[^.]*confirm|confirm[^.]*blank/i);
  assert.match(ownerSection('Permissions justification'), /ACCESS_LOCAL_NETWORK/);
});

test('source keys resolve to the original dated Google, Android and Cloudflare URLs', () => {
  const sources = ownerSection('Sources');
  assert.match(sources, /2027-01-01/);
  const links = [...sources.matchAll(/^\- (G\d+s?|C\d+[a-z]?) \[[^\]]+\]\((https:\/\/[^)]+)\)/gm)];
  const urls = new Map(links.map(([, key, url]) => [key, url]));
  assert.equal(links.length, 21);
  assert.equal(urls.size, links.length);
  const google = { G1: 10787469, G2: 10144311, G3: 13327111, G4: 15748846, G5: 9859455,
    G6: 9214102, G7: 16558241, G8: 13392821, G11: 6048248 };
  for (const [key, id] of Object.entries(google)) {
    assert.equal(urls.get(key), `https://support.google.com/googleplay/android-developer/answer/${id}?hl=en`, key);
  }
  assert.equal(urls.get('G1s'), 'https://storage.googleapis.com/support-kms-prod/b5v9It2EgwrgyY1gPFVB3jPUypc5lL3oNg2G');
  const android = { G9: 'privacy-and-security/local-network-permission', G10: 'reference/android/Manifest.permission',
    G12: 'guide/topics/permissions/overview' };
  for (const [key, path] of Object.entries(android)) {
    assert.equal(urls.get(key), `https://developer.android.com/${path}?hl=en&auto_signin=false`, key);
  }
  const cloudflare = { C1: 'reference/measurement-endpoints/', C2: '', C2a: 'get-started/', C3: 'platform/limits/',
    C4: 'reference/error-codes/', C5: 'guides/authorization-tokens/' };
  for (const [key, path] of Object.entries(cloudflare)) {
    assert.equal(urls.get(key), `https://developers.cloudflare.com/network-quality/${path}`, key);
  }
  assert.equal(urls.get('C6'), 'https://www.cloudflare.com/privacypolicy/');
  assert.equal(urls.get('C7'), 'https://raw.githubusercontent.com/cloudflare/speedtest/main/README.md');
});
