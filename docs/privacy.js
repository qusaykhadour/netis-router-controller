'use strict';

const root = document.documentElement;
const en = document.getElementById('en');
const ar = document.getElementById('ar');
const language = document.getElementById('language');
const theme = document.getElementById('theme');
const requested = new URLSearchParams(location.search).get('lang');
let arabic = requested === 'ar' || (requested !== 'en' && /^ar\b/i.test(navigator.language));
let light = matchMedia('(prefers-color-scheme: light)').matches;

function render() {
  root.lang = arabic ? 'ar' : 'en';
  root.dir = arabic ? 'rtl' : 'ltr';
  root.dataset.theme = light ? 'light' : 'dark';
  en.hidden = arabic;
  ar.hidden = !arabic;
  document.title = (arabic ? 'سياسة الخصوصية' : 'Privacy policy') + ' — Netis Router Controller';
  language.textContent = arabic ? 'English' : 'العربية';
  language.lang = arabic ? 'en' : 'ar';
  language.dir = arabic ? 'ltr' : 'rtl';
  theme.textContent = arabic ? (light ? 'الوضع الداكن' : 'الوضع الفاتح') : (light ? 'Dark mode' : 'Light mode');
}

language.addEventListener('click', () => { arabic = !arabic; render(); });
theme.addEventListener('click', () => { light = !light; render(); });
render();
language.hidden = false;
theme.hidden = false;
