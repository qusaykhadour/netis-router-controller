'use strict';

// All data is local to this page. No router, speed-test, GitHub or device APIs.
const $ = selector => document.querySelector(selector);
const root = document.documentElement;
const screenEl = $('#screen');
const tabs = $('.tabbar');
const motion = matchMedia('(prefers-reduced-motion: reduce)');
let arabic = navigator.language.toLowerCase().startsWith('ar');
let light = false;
let paused = motion.matches;
const t = (en, ar) => arabic ? ar : en;
const htmlEscapes = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, ch => htmlEscapes[ch]);
}
function safeHref(url) {
  const value = String(url ?? '').trim();
  return /^https?:\/\//i.test(value) ? value : '#';
}
const appVersion = 'v2.1.0';
const demoUpdateVersion = 'v2.2.0'; // Fictional; never used as a release link.
const demoMeasurements = ['18', '94.2', '22.7'];
const developerProfiles = [
  ['facebook', 'https://www.facebook.com/QUSAY.KHADOUR', 'Facebook', 'فيسبوك'],
  ['github', 'https://github.com/qusaykhadour', 'GitHub', 'جيت هب']
];
const brandPaths = {
  facebook: 'M13.7 22v-9h3l.45-3.5H13.7V7.3c0-1 .28-1.7 1.73-1.7h1.87V2.5c-.32-.04-1.43-.14-2.72-.14-2.7 0-4.55 1.65-4.55 4.68V9.5H7V13h3.03v9z',
  github: $('.github svg path').getAttribute('d')
};
const paths = {
  home: 'M3 10 12 3 21 10V19Q21 21 19 21H15V14H9V21H5Q3 21 3 19Z',
  network: 'M9 3H15V8H9ZM3 16H9V21H3ZM15 16H21V21H15ZM12 8V12M6 16V12H18V16',
  apps: 'M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM17.5 14V21M14 17.5H21',
  system: 'M3 6H13M17 6H21M3 18H7M11 18H21M3 12H7M11 12H21M13 6a2 2 0 1 0 4 0 2 2 0 0 0-4 0M7 12a2 2 0 1 0 4 0 2 2 0 0 0-4 0M7 18a2 2 0 1 0 4 0 2 2 0 0 0-4 0',
  globe: 'M2.4 12a9.6 9.6 0 1 0 19.2 0 9.6 9.6 0 1 0-19.2 0M2.5 12h19M12 2.4C6.6 7 6.6 17 12 21.6C17.4 17 17.4 7 12 2.4Z',
  devices: 'M10 17H4Q2 17 2 15V6Q2 4 4 4H17Q19 4 19 6V7M6 20H11M8 17v3M14 10H21V21H14ZM17 18.5H18',
  wifi: 'M2 8.4Q12-.5 22 8.4M5.5 12Q12 6 18.5 12M9 15.5Q12 12.7 15 15.5M11.7 19a.3.3 0 1 0 .6 0 .3.3 0 1 0-.6 0',
  login: 'M5 12Q5 10 7 10H17Q19 10 19 12V19Q19 21 17 21H7Q5 21 5 19ZM8 10V7a4 4 0 0 1 8 0V10M12 14V17',
  gear: 'M10 2.5H14L14.8 5.2L17 6.5L19.6 5.9L21.7 9.4L19.8 11.3V13L21.6 14.8L19.5 18.3L17 17.6L14.8 19L14 21.5H10L9.2 19L7 17.6L4.5 18.3L2.4 14.8L4.2 13V11L2.4 9.2L4.5 5.7L7 6.5L9.2 5.2ZM8.5 12a3.5 3.5 0 1 0 7 0 3.5 3.5 0 1 0-7 0',
  next: 'M9 5 16 12 9 19', back: 'M21 12H3M11 4 3 12 11 20',
  clock: 'M2.5 12a9.5 9.5 0 1 0 19 0 9.5 9.5 0 0 0-19 0M12 6.5V12L15.5 14',
  reset: 'M20 10a8.4 8.4 0 1 1-2.1-4L20 8M20 3V8H15',
  speed: 'M3.4 17.5a10 10 0 1 1 17.2 0ZM11 14a1 1 0 1 0 2 0 1 1 0 0 0-2 0M13 13 17 8M5.5 12H6.5M8 8 8.6 8.6M12 6V7',
  guest: 'M4 20V18A5 5 0 0 1 9 13H11A5 5 0 0 1 16 18V20M6 7a4 4 0 1 0 8 0 4 4 0 0 0-8 0M17 10H23M20 7V13',
  ban: 'M2.5 12a9.5 9.5 0 1 0 19 0 9.5 9.5 0 0 0-19 0M5.3 5.3 18.7 18.7',
  router: 'M3 13Q3 11 5 11H19Q21 11 21 13V18Q21 20 19 20H5Q3 20 3 18ZM5 11V5M19 11V5M12 11V3M6 15.5H7M10 15.5H11M16 15.5H18',
  lan: 'M3 5H21V17H16V20H8V17H3ZM7 5V10M10.3 5V10M13.7 5V10M17 5V10',
  shield: 'M12 2 21 6V11Q21 18 12 22 3 18 3 11V6ZM8 12 11 15 16 9',
  tv: 'M3 7H21V20H3ZM8 3l4 4 4-4M8 23h8',
  fingerprint: 'M5 11a7 7 0 0 1 14 0v2M3 7a10 10 0 0 1 18 0M4 16l1-3M6 20q2-3 2-9a4 4 0 0 1 8 0q0 6 3 8M12 10q0 7-2 11M14 17l1 4M20 15l1 1',
  info: 'M2 12a10 10 0 1 0 20 0 10 10 0 0 0-20 0M12 11V17M12 7v.2',
  tools: 'M20 6a6 6 0 0 1-7.1 7.1L6 20a2.15 2.15 0 1 1-3-3l7-7A6 6 0 0 1 17 3l-4 4 3 3Z',
  sun: 'M7.5 12a4.5 4.5 0 1 0 9 0 4.5 4.5 0 0 0-9 0M12 2V4M12 20v2M2 12H4M20 12h2M5 5l1.4 1.4M17.6 17.6 19 19M5 19l1.4-1.4M17.6 6.4 19 5',
  moon: 'M21 14A9.5 9.5 0 0 1 10 3a9.2 9.2 0 1 0 11 11Z',
  battery: 'M2 7H19V17H2ZM22 11v2M5 10H15V14H5Z',
  download: 'M12 3V15M7 10l5 5 5-5M3 16v3q0 2 2 2h14q2 0 2-2v-3',
  pause: 'M8 5V19M16 5V19', play: 'M6 4 20 12 6 20Z'
};
function icon(name, cls = '') {
  const isBrand = Object.hasOwn(brandPaths, name);
  const pathData = isBrand ? brandPaths[name] : (Object.hasOwn(paths, name) ? paths[name] : '');
  const attrs = isBrand
    ? 'fill="currentColor"'
    : 'fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"';
  return `<svg class="icon ${escapeHtml(cls)}" viewBox="0 0 24 24" ${attrs} aria-hidden="true"><path d="${escapeHtml(pathData)}"/></svg>`;
}
document.querySelectorAll('[data-icon]').forEach(el => { el.innerHTML = icon(el.dataset.icon); });
$('#waves').innerHTML = `<svg viewBox="0 0 1200 420" preserveAspectRatio="none" aria-hidden="true">
  <defs><linearGradient id="wave"><stop stop-color="#1461ed"/><stop offset=".54" stop-color="#40dfff"/><stop offset="1" stop-color="#3477ff"/></linearGradient></defs>
  <g fill="none" stroke="url(#wave)">${Array.from({length: 26}, (_, i) =>
    `<path d="M0 ${145 + 5*i} C275 ${118 - 8*i} 338 ${402 + i} 599 ${195 + 3*i} S919 ${-57 + 11*i} 1200 ${155 + i*7}" opacity="${.58 - .017*i}"/>`).join('')}</g></svg>`;

const translations = [...document.querySelectorAll('[data-ar]')].map(el => [el, el.textContent]);
const clients = [['Pixel 9', 'devices'], ['Studio laptop', 'lan'], ['Living room TV', 'tv'], ['Tablet', 'devices']];
const names = ['Pulse Home', 'Studio', 'Home 2.4G'];
const channels = ['Auto', '1', '6', '11'];
const tabNames = ['home', 'network', 'apps', 'system'];
const shortcuts = ['login', 'home', 'wifi', 'devices', 'tools', 'info', 'system'];
const labels = {
  login: ['Sign in', 'الدخول'], home: ['Home', 'الرئيسية'], wifi: ['Wi-Fi', 'الواي فاي'],
  devices: ['Devices', 'الأجهزة'], tools: ['Tools', 'الأدوات'], info: ['Router', 'الراوتر'],
  network: ['Network', 'الشبكة'], apps: ['Apps', 'التطبيقات'], system: ['System', 'النظام']
};
const sections = {wifi:'network', review:'network', lan:'network', wan:'network', limits:'apps', usage:'apps', tools:'system', reboot:'system', info:'system', device:'devices', block:'devices'};
const label = id => t(...labels[id]);
const onOff = on => on ? t('On','مفعّل') : t('Off','معطّل');
const samples = [1.4,2.8,1.8,2.3,4.9,3.1,2.6,3.8,2.3,1.5,2.4,5.66,3.4,3.9,2.1,2.8,4.82];
function initialState() {
  return {page:'home', filled:false, saved:{ssid:0, channel:2, hidden:false, guest:false}, draft:null,
    selected:0, blocked:new Set(), qos:false, limit:0, trace:false, result:false, rebooted:false, speeds:[...samples],
    speedPhase:null, speedResult:false, updateAvailable:false, updateAlerts:false};
}
let state = initialState();
let noticeTimer;
let speedTimer;
function notify(text = '') {
  clearTimeout(noticeTimer);
  $('#notice').textContent = text;
  if (text) noticeTimer = setTimeout(() => notify(), 2300);
}
function tool(button, glyph, title) {
  button.title = title;
  button.setAttribute('aria-label', title);
  button.innerHTML = icon(glyph);
}
function appearance() {
  root.lang = arabic ? 'ar' : 'en';
  root.dir = arabic ? 'rtl' : 'ltr';
  root.dataset.theme = light ? 'light' : 'dark';
  $('meta[name="theme-color"]').content = light ? '#f2f8fc' : '#060e19';
  for (const [el, en] of translations) el.textContent = t(en, el.dataset.ar);
  const privacyLink = $('#privacy-link');
  if (privacyLink) privacyLink.href = `privacy.html?lang=${root.lang}`;
  $('.lang').setAttribute('aria-label', t('Switch to Arabic','التبديل إلى الإنجليزية'));
  $('.links').setAttribute('aria-label', t('Menu','القائمة'));
  $('#demo').setAttribute('aria-label', t('Interactive app simulator','محاكي التطبيق التفاعلي'));
  tabs.setAttribute('aria-label', t('Simulator navigation','تنقل المحاكي'));
  document.querySelectorAll('button[data-act="theme"]').forEach(button =>
    tool(button, light ? 'moon':'sun', light ? t('Dark mode','الوضع الداكن') : t('Light mode','الوضع الفاتح')));
  tool($('[data-act="reset"]'), 'reset', t('Reset demo','إعادة ضبط المحاكي'));
  tool($('[data-act="motion"]'), paused ? 'play':'pause', paused ? t('Resume graph','تشغيل المخطط') : t('Pause graph','إيقاف المخطط مؤقتاً'));
}

// Escape all text and attribute interpolations before rendering into HTML templates.
const tile = glyph => `<span class="tile">${icon(glyph)}</span>`;
const card = (html, pad = true) => `<div class="ph-card${pad ? ' pad':''}">${html}</div>`;
const row = (go, glyph, name, value = '') => `<button class="row" data-go="${escapeHtml(go)}">${tile(glyph)}<span class="grow">${escapeHtml(name)}</span><small><bdi>${escapeHtml(value)}</bdi></small>${icon('next','chev')}</button>`;
const pair = (name, value) => `<div class="choice"><span>${escapeHtml(name)}</span><bdi>${escapeHtml(value)}</bdi></div>`;
const toggle = (key, title, enabled) => `<button role="switch" class="choice" data-act="${escapeHtml(key)}" aria-checked="${Boolean(enabled)}">${escapeHtml(title)}<span class="track"></span></button>`;
const select = (key, title, options, index) => `<label class="choice">${escapeHtml(title)}<select dir="ltr" data-field="${escapeHtml(key)}">${options.map((name,i) => `<option${i===index ? ' selected':''}>${escapeHtml(name)}</option>`).join('')}</select></label>`;
const button = (act, text, alt = false, glyph = '') => `<button class="ph-btn${alt ? ' alt':''}" data-act="${escapeHtml(act)}">${glyph ? icon(glyph) : ''}${escapeHtml(text)}</button>`;
const confirmButtons = (key, text) => `<div class="ph-actions">${button('cancel',t('Cancel','إلغاء'),true)}${button(key,text)}</div>`;
const header = (glyph, title, back = 'home') => `<div class="ph-head">${tile(glyph)}<div><h2>${escapeHtml(title)}</h2></div><button class="round back" data-go="${escapeHtml(back)}" aria-label="${escapeHtml(t('Back','رجوع'))}">${icon('back')}</button></div>`;
const count = () => clients.length - state.blocked.size;
const uptime = () => state.rebooted ? '0h 01m' : '4d 16h 14m';
const wifiTitle = () => t('Wi-Fi settings','إعدادات الواي فاي');
const toolsTitle = () => t('System tools','أدوات النظام');
const infoTitle = () => t('Router information','معلومات الراوتر');
const speedTitle = () => t('Speed limits','حدود السرعة');
const quick = (route, glyph, text) => `<button data-go="${escapeHtml(route)}">${icon(glyph)}${escapeHtml(text)}</button>`;
const developerName = () => t('QUSAY KHADOUR','قصي خضور');
function developerLink([glyph, url, en, ar], showName = false) {
  const platform = t(en, ar);
  const name = developerName();
  const ariaLabel = t(`${name} on ${platform}`, `${name} على ${platform}`);
  return `<a class="${showName ? 'row' : 'round'}" href="${escapeHtml(safeHref(url))}" target="_blank" rel="noopener noreferrer"
    aria-label="${escapeHtml(ariaLabel)}">${showName
    ? `${tile(glyph)}<span class="grow">${escapeHtml(name)}<small>${escapeHtml(platform)}</small></span>${icon('next','chev')}` : icon(glyph)}</a>`;
}

function graph() {
  let y = 0;
  const curve = state.speeds.map((speed, i) => {
    const previous = y;
    const numeric = Number(speed);
    y = Math.round(88 - (Number.isFinite(numeric) ? numeric : 0) * 13);
    return i ? `C${i*20-10} ${previous} ${i*20-10} ${y} ${i*20} ${y}` : `M0 ${y}`;
  }).join(' ');
  return `<svg class="chart" aria-hidden="true" viewBox="0 0 320 94" preserveAspectRatio="none">
    <defs><linearGradient id="line"><stop stop-color="${light?'#075ac9':'#4790ff'}"/><stop offset="1" stop-color="${light?'#007781':'#7bf6ff'}"/></linearGradient>
      <linearGradient id="fill" x2="0" y2="1"><stop stop-color="#39bbff" stop-opacity=".47"/><stop offset="1" stop-color="#158fff" stop-opacity="0"/></linearGradient></defs>
    <path d="M0 10H320M0 36H320M0 62H320M0 88H320M0 10V88M53 10V88M106 10V88M160 10V88M213 10V88M266 10V88M320 10V88" stroke="currentColor" opacity=".16" stroke-dasharray="2 4"/>
    <path d="${curve} L320 89H0Z" fill="url(#fill)"/><path d="${curve}" stroke="url(#line)" fill="none" stroke-width="3"/>
    <circle cx="320" cy="${y}" r="10" fill="#39bbff" opacity=".24"/><circle cx="320" cy="${y}" r="4" fill="white" stroke="#12bcf2" stroke-width="2"/></svg>`;
}
function login() {
  return `<div class="login"><div class="login-top"><img src="assets/logo.svg" alt="">Netis
    <button data-act="lang">${escapeHtml(t('العربية','English'))}</button><button data-act="theme"></button></div>
    <img class="art" src="assets/router.svg" width="412" height="280" alt="Netis WF2409E">
    <h2>${escapeHtml(t('Welcome back','أهلاً بعودتك'))}</h2><bdi dir="ltr">Netis WF2409E · 192.168.1.1</bdi>
    <small>${escapeHtml(t('Demo only. No password or biometric data needed.','تجربة فقط. لا حاجة لكلمة مرور أو بصمة حقيقية.'))}</small>
    <button type="button" class="demo-password" data-act="fingerprint" aria-label="${escapeHtml(t('Simulate fingerprint autofill','محاكاة تعبئة كلمة المرور بالبصمة'))}">
      ${icon('fingerprint')}<span>${escapeHtml(state.filled ? '••••••••' : t('Admin password','كلمة مرور الإدارة'))}</span>
    </button>
    <button type="button" class="ph-btn" data-act="signin"${state.filled ? '' : ' disabled'}>${escapeHtml(t('Sign in to demo','تسجيل الدخول التجريبي'))}</button>
    <div class="login-socials">${developerProfiles.map(profile => developerLink(profile)).join('')}</div></div>`;
}
function traffic() {
  const latest = Number(state.speeds.at(-1));
  return `<div class="ph-card speed"><div class="speed-head">${escapeHtml(t('Router traffic (sample)','ترافيك الراوتر (تجريبي)'))}</div>
    <div dir="ltr" class="rate"><span id="rate">${escapeHtml((Number.isFinite(latest) ? latest : 0).toFixed(2))}</span>MB/s</div>
    <small>${escapeHtml(t('Estimated total upload and download','تقدير إجمالي للرفع والتنزيل'))}</small>
    <div id="graph">${graph()}</div><div class="ph-meta" dir="ltr"><span>${escapeHtml(t('1 min ago','قبل دقيقة'))}</span><span>${escapeHtml(t('30 s','٣٠ ث'))}</span><span>${escapeHtml(t('Now','الآن'))}</span></div></div>`;
}
function speedTest() {
  const phase = state.speedPhase;
  const captions = [t('Simulating ping…','محاكاة زمن الاستجابة…'), t('Simulating download…','محاكاة التنزيل…'), t('Simulating upload…','محاكاة الرفع…')];
  const metrics = [[t('Ping','زمن الاستجابة'),t('ms','مللي ثانية')], [t('Download','التنزيل'),t('Mbps','ميغابت/ث')], [t('Upload','الرفع'),t('Mbps','ميغابت/ث')]];
  return `<section class="ph-card speed" aria-labelledby="speed-test-title">
    <h3 id="speed-test-title">${escapeHtml(t('Internet speed test','اختبار سرعة الإنترنت'))}</h3>
    <small>${escapeHtml(t('Demo only · Android measures via Cloudflare','محاكاة فقط · القياس الفعلي بتطبيق أندرويد عبر Cloudflare'))}</small>
    <button type="button" class="ph-btn speed-go" data-act="speed-toggle">${escapeHtml(phase === null ? t('GO','ابدأ القياس') : t('Cancel','إلغاء'))}</button>
    <div class="speed-metrics">${metrics.map(([metricLabel,unit],i) => `<div><small>${escapeHtml(metricLabel)}</small><bdi>${escapeHtml((phase === null ? state.speedResult : i < phase) ? `${demoMeasurements[i]} ${unit}` : '—')}</bdi></div>`).join('')}</div>
    <p class="demo-feedback" role="status">${escapeHtml(phase === null ? (state.speedResult ? t('Sample result only','نتيجة تجريبية فقط') : '') : captions[phase])}</p></section>`;
}
function stopSpeedTest() {
  clearTimeout(speedTimer);
  state.speedPhase = null;
}
function advanceSpeedTest() {
  if (state.speedPhase === 2) {
    stopSpeedTest();
    state.speedResult = true;
  } else {
    state.speedPhase++;
    speedTimer = setTimeout(advanceSpeedTest, 550);
  }
  render(true);
}
function home() {
  const settingsLabel = state.updateAvailable ? t('Settings · Sample update available','الإعدادات · تحديث تجريبي متاح') : t('Settings','الإعدادات');
  return `<div class="ph-head">${tile('router')}<div><h2>${escapeHtml(t('My network','شبكتي'))}</h2><small dir="ltr">Netis WF2409E</small></div>
    <button data-go="system" class="round${state.updateAvailable ? ' update-badge' : ''}" aria-label="${escapeHtml(settingsLabel)}">${icon('gear')}</button></div>
    ${speedTest()}
    <div class="uptime">${icon('clock')}${escapeHtml(t('Uptime','مدة التشغيل'))}<bdi>${escapeHtml(uptime())}</bdi></div>` +
    card(row('devices','devices',t('Connected clients','الأجهزة المتصلة'),String(count())) + row('wifi','wifi',wifiTitle(),'2.4 GHz') +
      row('lan','lan',t('LAN','الشبكة المحلية'),'192.168.1.1') + row('wan','globe',t('Internet','الإنترنت'),'DHCP'),false) +
    `<h3>${escapeHtml(t('Quick access','وصول سريع'))}</h3><div class="quick">${quick('wifi','guest',t('Guests','الضيوف'))}${quick('limits','speed',speedTitle())}${quick('devices','ban',t('Blocking','الحظر'))}${quick('tools','reset',t('Restart','إعادة التشغيل'))}</div>`;
}
function wifi() {
  const d = state.draft;
  return header('wifi',wifiTitle()) + card(`<h3>${escapeHtml(t('Main network','الشبكة الرئيسية'))} · 2.4 GHz</h3>` +
    select('ssid',t('Network name','اسم الشبكة'),names,d.ssid) + pair(t('Security','الحماية'),'WPA2-PSK') +
    select('channel',t('Channel','القناة'),channels,d.channel) + toggle('hidden',t('Hide network','إخفاء الشبكة'),d.hidden)) +
    card(toggle('guest',t('Guest network','شبكة الضيوف'),d.guest) + (d.guest ? pair('SSID','Pulse Guest') : '')) +
    button('review',t('Review changes','مراجعة التغييرات'));
}
function review() {
  const d = state.draft;
  return header('wifi',t('Review changes','مراجعة التغييرات'),'wifi') + card(
    pair('SSID',names[d.ssid]) + pair(t('Channel','القناة'),channels[d.channel]) +
    pair(t('Hidden','الإخفاء'),onOff(d.hidden)) + pair(t('Guests','الضيوف'),onOff(d.guest)) +
    `<p>${escapeHtml(t('Only this demo will change. Your router is not connected.','ستتغيّر بيانات المحاكي فقط. لا يوجد اتصال براوترك.'))}</p>` + confirmButtons('save',t('Apply','تطبيق')));
}
function devices() {
  const list = clients.map(([name,glyph],i) => `<button data-act="device" data-id="${i}" class="device">${tile(glyph)}
    <span class="grow"><bdi>${escapeHtml(name)}</bdi><small><bdi>192.168.1.${11+i} · ${i===1?'LAN':'Wi-Fi'}</bdi></small></span>
    ${state.blocked.has(i) ? escapeHtml(t('Blocked','محظور')) : `<span class="online">${escapeHtml(t('Online','متصل'))}</span>`}${icon('next','chev')}</button>`);
  return header('devices',t('Connected clients','الأجهزة المتصلة')) + card(list.join(''),false) + card(row('limits','speed',speedTitle(),'QoS'),false);
}
function device(confirming) {
  const i = state.selected;
  const [name,glyph] = clients[i];
  const verb = state.blocked.has(i) ? t('Unblock','فك الحظر') : t('Block','حظر');
  return header(glyph,name,confirming?'device':'devices') + card(pair('IP',`192.168.1.${11+i}`) + pair('MAC',`02:00:00:00:00:0${i+1}`) +
    pair(t('Connection','الاتصال'),i===1?'LAN':'2.4 GHz') + (i===1?'':pair('RSSI',`−${41+i*4} dBm`)) +
    (confirming ? `<p>${escapeHtml(t('Change access for this simulated device only?','تغيير وصول هذا الجهاز التجريبي فقط؟'))}</p>` + confirmButtons('confirm-block',verb)
      : button('block',verb,true,'ban')));
}
function tools() {
  const trace = state.trace;
  const result = trace ? '1 · 192.168.1.1 · 4 ms' : '4 ms';
  return header('tools',toolsTitle(),'system') + card(`<h3>${escapeHtml(t('Diagnostics','التشخيص'))}</h3>
    <div class="tabs"><button data-act="method" aria-pressed="${!trace}">Ping</button><button data-act="method" data-trace="1" aria-pressed="${Boolean(trace)}">Traceroute</button></div>` +
    pair(t('Destination','الوجهة'),'192.168.1.1') + button('ping', t('Run demo test','بدء اختبار تجريبي')) +
    (state.result ? `<div id="result" role="status">${escapeHtml(t('Sample result','نتيجة تجريبية'))}: <bdi>${escapeHtml(result)}</bdi></div>` : '')) +
    card(`<button class="row" data-act="reboot">${tile('reset')}${escapeHtml(t('Restart router','إعادة تشغيل الراوتر'))}</button>` + row('info','router',infoTitle()),false);
}
function info() {
  return header('router',infoTitle(),'system') + card(pair(t('Model','الطراز'),'Netis WF2409E') + pair(t('Firmware','البرنامج الثابت'),'V4.0.1.4296') +
    pair(t('Uptime','مدة التشغيل'),uptime()) + pair('CPU','16%') + pair('RAM','56%') + pair('LAN','192.168.1.1') + pair('WAN','192.0.2.5'));
}
function aboutApp() {
  return card(`<div class="about-meta"><h3>${escapeHtml(t('About app','حول التطبيق'))}</h3><small><bdi dir="ltr">${escapeHtml(appVersion)}</bdi></small></div>` +
    developerProfiles.map(profile => developerLink(profile, true)).join('') +
    `<div class="pad demo-updates"><h3>${escapeHtml(t('GitHub Releases updates','تحديثات GitHub Releases'))}</h3>
      <p>${escapeHtml(t('Sample only. The Direct APK checks GitHub for updates. Google Play handles updates for its edition.','محاكاة فقط. النسخة المباشرة بتفحص التحديثات عبر GitHub، وGoogle Play بيدير تحديثات نسخته.'))}</p>
      <button type="button" class="ph-btn alt" data-act="update-check">${escapeHtml(t('Check for updates','البحث عن تحديثات'))}</button>
      <p class="demo-feedback" role="status">${state.updateAvailable ? `${escapeHtml(t('Sample update available:','تحديث تجريبي متاح:'))} <bdi dir="ltr">${escapeHtml(demoUpdateVersion)}</bdi><br>${escapeHtml(t('Sample release notes: small fixes and improvements.','ملاحظات الإصدار التجريبية: إصلاحات وتحسينات صغيرة.'))}` : ''}</p>
      ${toggle('update-alerts',t('Simulate notification permission','محاكاة إذن الإشعارات'),state.updateAlerts)}
      ${state.updateAvailable && state.updateAlerts ? button('update-preview',t('Preview update notification','معاينة إشعار التحديث'),true) : ''}</div>`, false);
}
function otherPages() {
  switch (state.page) {
    case 'network': return header('network',label('network')) + card(row('wifi','wifi',wifiTitle(),names[state.saved.ssid]) + row('wifi','guest',t('Guest network','شبكة الضيوف'),onOff(state.saved.guest)) + row('wan','globe',t('Internet','الإنترنت'),'DHCP') + row('lan','lan',t('Local network','الشبكة المحلية'),'LAN') + row('devices','devices',label('devices'),String(count())),false);
    case 'lan': return header('lan','LAN','network') + card(pair('IP','192.168.1.1') + pair(t('Subnet mask','قناع الشبكة'),'255.255.255.0') + pair('DHCP','192.168.1.10 – 192.168.1.99'));
    case 'wan': return header('globe','WAN','network') + card(pair(t('Connection','الاتصال'),'DHCP') + pair('IP','192.0.2.5') + pair(t('Gateway','البوابة'),'192.0.2.1') + pair('DNS','192.0.2.2'));
    case 'apps': return header('apps',t('Applications','التطبيقات')) + card(row('limits','speed',speedTitle(),'QoS') + row('devices','ban',t('Access control','التحكم بالوصول')) + row('usage','clock',t('Usage','الاستهلاك')),false);
    case 'usage': return header('clock',t('Estimated usage','الاستهلاك التقديري'),'apps') + traffic() + card(pair(t('Today','اليوم'),'1.42 GiB') + pair(t('Past week','آخر أسبوع'),'8.15 GiB') + `<p>${escapeHtml(t('Estimates cover sampled periods only.','يغطي التقدير الفترات التي تتوفر فيها عينات فقط.'))}</p>`);
    case 'limits': return header('speed',speedTitle(),'apps') + card(toggle('qos',t('Quality of service','جودة الخدمة'),state.qos) + (state.qos ? select('limit',t('Download limit','حد التنزيل'),['1 MB/s','2 MB/s','4 MB/s'],state.limit) : '') + `<p>${escapeHtml(t('Demo settings only. No actual traffic is limited.','إعدادات تجريبية لا تؤثر في سرعة شبكتك.'))}</p>`);
    case 'system': return header('system',label('system')) + card(row('tools','tools',toolsTitle()) + row('info','router',infoTitle()),false) + card(toggle('lang',t('Arabic interface','واجهة عربية'),arabic) + toggle('light',t('Light mode','الوضع الفاتح'),light)) + aboutApp() + card(row('login','login',t('Sign out','تسجيل الخروج')),false);
    case 'reboot': return header('reset',t('Restart router?','إعادة تشغيل الراوتر؟'),'tools') + card(`<p>${escapeHtml(t('This resets the simulated uptime. A real restart would temporarily disconnect Wi-Fi.','ستُصفّر مدة تشغيل المحاكي فقط. إعادة تشغيل الراوتر الحقيقي تقطع الاتصال مؤقتاً.'))}</p>` + confirmButtons('confirm-reboot',t('Restart','إعادة التشغيل')));
  }
}
const screens = {home, login, wifi, review, devices, device:() => device(false), block:() => device(true), tools, info};
function render(keepPosition = false) {
  const scroll = keepPosition ? screenEl.scrollTop : 0;
  const active = document.activeElement;
  const focusKey = keepPosition && screenEl.contains(active) ? active.dataset.act : '';
  const page = state.page;
  const section = sections[page] || page;
  const selected = tabNames.includes(section) ? section : 'home';
  screenEl.dataset.page = page;
  screenEl.innerHTML = (Object.hasOwn(screens, page) ? screens[page]() : otherPages()) || '';
  screenEl.setAttribute('aria-label',screenEl.querySelector('h2').textContent);
  screenEl.scrollTop = scroll;
  tabs.hidden = page === 'login';
  tabs.innerHTML = tabs.hidden ? '' : tabNames.map(key => `<button data-go="${escapeHtml(key)}" ${key===selected?'aria-current="page"':''}>${icon(key)}${escapeHtml(label(key))}</button>`).join('');
  $('#shortcuts').innerHTML = shortcuts.map(key => `<button data-go="${escapeHtml(key)}" aria-pressed="${key===page || (!shortcuts.includes(page) && key===section)}">${icon(key)}${escapeHtml(label(key))}</button>`).join('');
  appearance();
  if (focusKey) {
    const escapedFocusKey = typeof CSS !== 'undefined' && typeof CSS.escape === 'function' ? CSS.escape(focusKey) : focusKey.replace(/["\\]/g, '\\$&');
    screenEl.querySelector(`[data-act="${escapedFocusKey}"]`)?.focus({preventScroll:true});
  }
}
function go(page) {
  notify();
  if (page !== 'home') stopSpeedTest();
  if (page==='wifi' && state.page!=='review') state.draft = {...state.saved};
  if (page==='login') state.filled = false;
  if (page==='tools') state.result = false;
  state.page = page;
  render();
  screenEl.focus({preventScroll:true});
}
screenEl.addEventListener('change', event => {
  const {dataset,selectedIndex} = event.target;
  if (dataset.field==='limit') state.limit = selectedIndex;
  if (['channel','ssid'].includes(dataset.field)) state.draft[dataset.field] = selectedIndex;
});
document.addEventListener('click', event => {
  const control = event.target.closest('[data-go],[data-act]');
  if (!control) return;
  const {go:page, act, id, trace} = control.dataset;
  if (page) {
    event.preventDefault();
    const outside = !$('#phone').contains(control);
    go(page);
    if (outside) $('#demo').scrollIntoView({block:'nearest'});
    return;
  }
  notify();
  switch (act) {
    case 'lang': arabic = !arabic; break;
    case 'light': case 'theme': light = !light; break;
    case 'motion': paused = !paused; appearance(); return;
    case 'reset': stopSpeedTest(); state = initialState(); go('home'); notify(t('Demo reset','تمت إعادة ضبط المحاكي')); return;
    case 'speed-toggle':
      if (state.speedPhase !== null) { stopSpeedTest(); }
      else { state.speedPhase = 0; speedTimer = setTimeout(advanceSpeedTest, 550); }
      break;
    case 'update-check': state.updateAvailable = true; break;
    case 'update-alerts': state.updateAlerts = !state.updateAlerts; break;
    case 'update-preview': notify(t('Sample notification: New app version available','إشعار تجريبي: إصدار جديد من التطبيق متاح')); return;
    case 'fingerprint': state.filled = true; notify(t('Demo unlocked. Tap Sign in.','تمت التعبئة التجريبية. اضغط تسجيل الدخول.')); break;
    case 'signin': if (state.filled) go('home'); return;
    case 'hidden': case 'guest': state.draft[act] = !state.draft[act]; break;
    case 'review': go('review'); return;
    case 'save': state.saved = {...state.draft}; go('wifi'); notify(t('Applied to demo only','طُبّقت على المحاكي فقط')); return;
    case 'device': state.selected = Number(id); go('device'); return;
    case 'block': go('block'); return;
    case 'confirm-block':
      if (!state.blocked.delete(state.selected)) state.blocked.add(state.selected);
      go('devices'); return;
    case 'cancel': go({review:'wifi',block:'device',reboot:'tools'}[state.page]); return;
    case 'qos': state.qos = !state.qos; break;
    case 'method': state.trace = Boolean(trace); state.result = false; break;
    case 'ping': state.result = true; break;
    case 'reboot': go('reboot'); return;
    case 'confirm-reboot': state.rebooted = true; go('home'); notify(t('Demo restarted','تمت إعادة تشغيل المحاكي')); return;
    default: return;
  }
  render(true);
});
motion.addEventListener('change', () => { paused = motion.matches; appearance(); });
// Update only the graph and numeric reading; never replace a focused control on a tick.
setInterval(() => {
  if (state.page!=='usage' || paused || document.hidden) return;
  const next = 1.1 + Math.random()*4.6;
  state.speeds.shift();
  state.speeds.push(next);
  $('#rate').textContent = next.toFixed(2);
  $('#graph').innerHTML = graph();
}, 2000);
render();
