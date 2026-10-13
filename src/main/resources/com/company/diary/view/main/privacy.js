// Diary privacy layer, runs once per page. Settings live in this browser only (localStorage).
(function () {
  if (window.__diaryPrivacy) { return; }
  window.__diaryPrivacy = true;
  var KEY = 'diary.privacy';
  var DEFAULTS = { focus: true, shutterSec: 30, hideMin: 5, paranoid: false };
  function read() {
    try { return Object.assign({}, DEFAULTS, JSON.parse(localStorage.getItem(KEY) || '{}')); }
    catch (e) { return Object.assign({}, DEFAULTS); }
  }
  var html = document.documentElement;
  function apply() {
    var s = read();
    html.classList.toggle('diary-focus-on', !!s.focus);
    html.classList.toggle('diary-paranoid', !!s.paranoid);
  }
  window.diaryPrivacy = {
    read: read,
    write: function (s) { try { localStorage.setItem(KEY, JSON.stringify(Object.assign(read(), s))); } catch (e) { } apply(); }
  };

  // no translation services, no spell checkers, no form history
  html.setAttribute('translate', 'no');
  html.classList.add('notranslate');
  html.spellcheck = false;
  function harden(root) {
    if (!root.querySelectorAll) { return; }
    root.querySelectorAll('input, textarea').forEach(function (e) {
      e.spellcheck = false;
      if (!e.hasAttribute('autocomplete')) { e.setAttribute('autocomplete', 'off'); }
      e.setAttribute('autocorrect', 'off');
    });
  }
  harden(document);
  new MutationObserver(function (ms) {
    ms.forEach(function (m) { m.addedNodes.forEach(function (n) { harden(n); }); });
  }).observe(document.body, { childList: true, subtree: true });
  apply();

  // the shutter: blur everything when idle or when the page loses focus; a key or a click lifts it
  // activity is shared by all tabs of the diary: an idle background tab must not hide the one in use
  var SHARED = 'diary.lastActivity';
  var last = Date.now();
  var active = false;
  var lastShared = 0;
  function share() {
    if (Date.now() - lastShared > 1000) {
      lastShared = Date.now();
      try { localStorage.setItem(SHARED, String(last)); } catch (e) { }
    }
  }
  function lastAnywhere() {
    var other = 0;
    try { other = parseInt(localStorage.getItem(SHARED) || '0', 10) || 0; } catch (e) { }
    return Math.max(last, other);
  }
  function shutter(on) { html.classList.toggle('diary-shutter', on); }
  function lift() {
    last = Date.now();
    active = true;
    share();
    window.__diaryHidden = false;
    if (html.classList.contains('diary-shutter')) { shutter(false); }
  }
  ['keydown', 'pointerdown', 'wheel', 'touchstart'].forEach(function (t) { window.addEventListener(t, lift, true); });
  window.addEventListener('mousemove', function () { last = Date.now(); active = true; share(); }, true);
  document.addEventListener('visibilitychange', function () { if (document.hidden) { shutter(true); } });
  window.addEventListener('blur', function () { shutter(true); });

  // full paranoid: hold the mouse on a block (or Alt in a field) to read it
  function revealTarget(el) { return el && el.closest ? el.closest('.diary-block, .diary-sensitive') : null; }
  var revealed = null;
  function hide() { if (revealed) { revealed.classList.remove('diary-reveal'); revealed = null; } }
  window.addEventListener('pointerdown', function (e) {
    if (!html.classList.contains('diary-paranoid')) { return; }
    var t = revealTarget(e.target);
    if (t) { hide(); revealed = t; t.classList.add('diary-reveal'); }
  }, true);
  ['pointerup', 'pointercancel'].forEach(function (t) { window.addEventListener(t, hide, true); });
  window.addEventListener('keydown', function (e) {
    if (e.key === 'Alt' && html.classList.contains('diary-paranoid')) {
      var t = revealTarget(document.activeElement);
      if (t) { hide(); revealed = t; t.classList.add('diary-reveal'); }
    }
  }, true);
  window.addEventListener('keyup', function (e) { if (e.key === 'Alt') { hide(); } }, true);

  // Ctrl+Shift+H: "Hide all" from anywhere
  window.addEventListener('keydown', function (e) {
    if (e.ctrlKey && e.shiftKey && (e.code === 'KeyH' || e.key === 'H' || e.key === 'h') && window.diaryHideAll) {
      e.preventDefault();
      if (document.activeElement && document.activeElement.blur) { document.activeElement.blur(); }
      setTimeout(function () { window.diaryHideAll(); }, 150);
    }
  }, true);
  window.addEventListener('blur', hide);

  var lastPing = Date.now();
  setInterval(function () {
    var s = read();
    var idle = (Date.now() - last) / 1000;
    if (s.shutterSec > 0 && idle >= s.shutterSec) { shutter(true); }
    // "Hide all" by itself after a while without activity
    var idleEverywhere = (Date.now() - lastAnywhere()) / 1000;
    if (s.hideMin > 0 && idleEverywhere >= s.hideMin * 60 && window.diaryHideAll && !window.__diaryHidden) {
      window.__diaryHidden = true;
      // send what is being typed before the screens drop it
      if (document.activeElement && document.activeElement.blur) { document.activeElement.blur(); }
      setTimeout(function () { window.diaryHideAll(); }, 200);
    }
    // tell the server the user is still here, so it does not hide the diary meanwhile
    if (active && Date.now() - lastPing >= 30000 && window.diaryActivity) {
      active = false;
      lastPing = Date.now();
      window.diaryActivity();
    }
  }, 1000);
})();
