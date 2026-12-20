// ==UserScript==
// @name Bili Mobile Lite
// @namespace local.bililite.vi
// @version 2.0.5
// @description Mở video trong trình phát web Bilibili Mobile hoặc ứng dụng BiliDub.
// @match https://m.bilibili.com/*
// @match https://www.bilibili.com/bangumi/play/*
// @match https://bilibili.com/bangumi/play/*
// @grant none
// @inject-into auto
// @run-at document-start
// ==/UserScript==

(() => {
  'use strict';
  if (window.top !== window.self) return;

  function video(raw) {
    if (!raw) return;
    let u;
    try { u = new URL(raw, location.href); } catch { return; }
    const web = /^https?:$/.test(u.protocol) && /^(?:(?:www|m)\.)?bilibili\.com$/.test(u.hostname);
    const id = (web ? u.pathname.match(/^\/(?:[a-z]{2}(?:-[a-z]{2})?\/)?video\/(BV\w+|av\d+|\d+)\/?$/i)
                    : raw.match(/^(?:bilibili|bili|intent):\/\/video\/(BV\w+|av\d+|\d+)(?:[/?#]|$)/i))?.[1];
    if (!id) return;
    const p = u.searchParams.get('p');
    return { id: /^\d+$/.test(id) ? 'av' + id : id, p: /^[1-9]\d*$/.test(p) ? p : '1' };
  }

  function cardVideo(el) {
    const card = el.closest('[data-bvid],[data-aid],[data-avid],[data-video-id],.video-card,.m-video-card,.video-item,[class*="video-card"],[class*="recommend-item"],[class*="related-item"]');
    if (!card) return;
    const links = card.querySelectorAll('a[href*="/video/"]');
    if (links.length > 1) return;
    if (links.length) return video(links[0].href);
    const d = card.dataset;
    const props = card.__vue__?.$props || card.__vueParentComponent?.props;
    const item = props?.video || props?.item || props?.info || props?.data;
    return video('/video/' + (d.bvid || d.aid || d.avid || d.videoId || item?.bvid || item?.aid || ''));
  }

  // Only this user's explicit button click may launch the BiliDub intent.
  let dubButton, approvedIntent = '', approvedUntil = 0;
  function dubTarget() {
    const u = new URL(location.href);
    const pgc = /^(?:www\.|m\.)?bilibili\.com$/.test(u.hostname) &&
      u.pathname.match(/^\/bangumi\/play\/((?:ss|ep)[1-9][0-9]{0,19})\/?$/);
    return pgc ? { pgc: pgc[1] } : video(location.href);
  }
  function dubIntent(v) {
    if (v?.pgc) return 'intent://video?url=' +
      encodeURIComponent('https://www.bilibili.com/bangumi/play/' + v.pgc) +
      '#Intent;scheme=bilidub;package=io.nmd29.bilidub;end';
    if (!v || !/^(BV[0-9A-Za-z]{10}|av[0-9]{1,20})$/.test(v.id) || !/^[1-9][0-9]{0,5}$/.test(v.p)) return '';
    const url = new URL('https://www.bilibili.com/video/' + v.id + '/');
    if (v.p !== '1') url.searchParams.set('p', v.p);
    return 'intent://video?url=' + encodeURIComponent(url.href) +
      '#Intent;scheme=bilidub;package=io.nmd29.bilidub;end';
  }
  function approvedLaunch(raw) {
    if (!approvedIntent || Date.now() > approvedUntil) return false;
    try { return new URL(raw).href === new URL(approvedIntent).href; }
    catch { return false; }
  }
  function removeDubButton() {
    dubButton?.remove();
    dubButton = null;
  }
  function syncDubButton(v) {
    if (!dubIntent(v) || !document.body) { removeDubButton(); return; }
    if (dubButton?.isConnected) return;
    dubButton = document.createElement('button');
    dubButton.type = 'button';
    dubButton.id = 'bili-lite-open-bilidub';
    dubButton.textContent = 'Mở bằng BiliDub';
    dubButton.setAttribute('aria-label', 'Mở video hiện tại bằng BiliDub');
    dubButton.style.cssText = [
      'position:fixed!important', 'right:12px!important',
      'bottom:calc(16px + env(safe-area-inset-bottom, 0px))!important',
      'z-index:2147483647!important', 'display:block!important',
      'padding:11px 16px!important', 'border:0!important',
      'border-radius:24px!important', 'background:#087f8c!important',
      'color:#fff!important', 'font:600 14px/1.35 system-ui,sans-serif!important',
      'box-shadow:0 3px 10px #0005!important', 'width:auto!important',
      'max-width:calc(100vw - 24px)!important', 'height:auto!important',
      'white-space:nowrap!important', 'touch-action:manipulation!important'
    ].join(';');
    dubButton.addEventListener('click', e => {
      e.preventDefault();
      e.stopImmediatePropagation();
      const intent = dubIntent(dubTarget());
      if (!intent) { removeDubButton(); return; }
      approvedIntent = intent;
      approvedUntil = Date.now() + 2000;
      location.assign(intent);
    });
    document.body.append(dubButton);
  }

  // Only intercept ordinary taps on videos, leaving other page actions alone.
  window.addEventListener('click', e => {
    if (e.button || e.metaKey || e.ctrlKey || e.altKey || e.shiftKey) return;
    const el = e.target;
    if (!(el instanceof Element) || dubButton?.contains(el) || el.closest('input,textarea,video,[contenteditable=true]')) return;
    const href = el.closest('a[href]')?.getAttribute('href');
    const v = video(href) || ((!href || /^(?:#|javascript:|bilibili:|bili:|intent:|https?:\/\/(?:app|d|download)\.bilibili\.com\/)/i.test(href)) && cardVideo(el));
    const current = video(location.href);
    if (current && (v?.id === current.id && v.p === current.p ||
        (!v && el.closest('button,a,span,[class*="play"]')?.textContent.trim() === '立即播放'))) {
      e.preventDefault();
      e.stopImmediatePropagation();
      mount();
      window.scrollTo({ top: 0, behavior: 'instant' });
      return;
    }
    if (!v) {
      if (href && launch(href) && video(location.href)) {
        e.preventDefault();
        e.stopImmediatePropagation();
      }
      return;
    }
    e.preventDefault();
    e.stopImmediatePropagation();
    location.assign('/video/' + v.id + '/' + (v.p === '1' ? '' : '?p=' + v.p));
  }, true);

  // Block app launches on the watch page, without changing links elsewhere.
  function launch(raw) {
    return /^(?:(?:bilibili|bili|intent|market):|https?:\/\/(?:(?:app|dl|download|d)\.bilibili\.com\/|(?:m|www)\.bilibili\.com\/(?:app|openapp|download)(?:[/?#]|$)))/i.test(raw);
  }
  window.navigation?.addEventListener('navigate', e => {
    if (e.cancelable && video(location.href) && launch(e.destination.url) && !approvedLaunch(e.destination.url)) e.preventDefault();
  });

  try {
    const open = window.open;
    window.open = function(url, ...args) {
      if (video(location.href) && launch(String(url)) && !approvedLaunch(String(url))) return null;
      return open.call(this, url, ...args);
    };
  } catch { /* Some browsers protect window.open. */ }

  let frame, replaced, key, space;
  function reset() {
    document.querySelectorAll('[data-bili-preview]').forEach(n => n.removeAttribute('data-bili-preview'));
    frame?.remove();
    space?.remove();
    space = null;
    replaced?.removeAttribute('data-bili-web-replaced');
    document.documentElement.classList.remove('bili-lite-web-active');
    frame = replaced = key = null;
  }

  function findSlot(app) {
    const slot = app.querySelector('.m-video-player,.video-share .player-container,.video-share bilibili-player,.player-container');
    if (slot && !slot.querySelector('.related,.recommend,a[href*="/video/"]')) return slot;
    // Some mobile pages render a preview card with an immediate-play prompt.
    for (const b of app.querySelectorAll('button,a,span,div,p')) {
      if (b.childElementCount > 1 || b.textContent.trim() !== '立即播放' || b.closest('.related,.recommend')) continue;
      let row = b;
      for (let i = 0; i < 5 && row && row !== app; i++, row = row.parentElement) {
        if ((frame && row.contains(frame)) || row.querySelector('.related,.recommend') ||
            row.querySelectorAll('img').length > 1 || row.textContent.length > 220) break;
        if (row.querySelector('img,picture,[class*="cover"]')) return row;
      }
      return b;
    }
  }

  // Mobile share pages can reserve space for a fixed preview above the grid.
  // Keep the grid intact and supply only the missing height.
  let pending = false;
  function layout() {
    if (pending) return;
    pending = true;
    requestAnimationFrame(() => {
      pending = false;
      if (!frame?.isConnected || !space?.isConnected || !replaced?.isConnected) return;
      const app = space.parentElement;
      const height = frame.getBoundingClientRect().height;
      if (!height) return;
      let preview;
      for (let n = replaced; n && n !== app; n = n.parentElement) {
        if (n.querySelectorAll('a[href*="/video/"]').length > 1 || n.querySelector('.related,.recommend,.video-card')) break;
        if (getComputedStyle(n).position === 'fixed') preview = n;
      }
      if (preview && !preview.contains(space)) {
        preview.setAttribute('data-bili-preview', preview.querySelector('header,.m-head') ? 'scroll' : 'hide');
      }
      // A separate fixed banner may survive removal of the cover.
      for (const el of app.querySelectorAll('button,a,span,div')) {
        if (el.childElementCount > 1 || el.closest('[data-bili-preview],[data-bili-web-replaced]')) continue;
        if (!/^打开App[，,]/i.test(el.textContent.trim())) continue;
        if (!el.querySelector('img,video,iframe')) el.setAttribute('data-bili-preview','');
      }
      // The natural-search layout keeps a second preview and reserves 66.13vmin
      // above recommendations. It is hidden by the scoped CSS below, so the
      // single spacer must account for exactly the iframe height.
      if (app.querySelector('.video-natural-search > .m-video-related')) {
        if (Math.abs(space.getBoundingClientRect().height - height) > 1)
          space.style.setProperty('height', height + 'px', 'important');
        return;
      }
      if (scrollY > 1 || !app.isConnected) return;
      let top = Infinity;
      const candidates = app.querySelectorAll('a[href*="/video/"],[data-bvid],.video-card,.m-video-card,[class*="video-item"],[class*="related-item"],img');
      for (const el of candidates) {
        if (el.closest('header,.m-head,[data-bili-preview],[data-bili-web-replaced]')) continue;
        const r = el.getBoundingClientRect();
        if (r.width < innerWidth * .27 || r.height < 32 || r.right <= 0 || r.left >= innerWidth) continue;
        top = Math.min(top, r.top);
        if (top < Infinity) break;
      }
      if (!Number.isFinite(top)) return;
      const supplied = space.getBoundingClientRect().height;
      const reserved = top - supplied;
      const target = reserved > height * .55 ? Math.max(0, height + 8 - reserved) : height;
      if (Math.abs(target - supplied) > 1) space.style.setProperty('height', target + 'px', 'important');
    });
  }

  function mount() {
    const v = video(location.href);
    const app = document.querySelector('#app') || document.body;
    syncDubButton(dubTarget());
    if (!v || !app) { if (frame) reset(); return; }
    const next = v.id + ':' + v.p;
    if (key !== next || !frame?.isConnected) reset();
    if (!replaced?.isConnected) replaced = null;
    for (const modal of document.querySelectorAll('[role="dialog"],dialog,[class*="popup"],[class*="dialog"],[class*="modal"]')) {
      if (modal.hasAttribute('data-bili-web-replaced') || (frame && modal.contains(frame)) ||
          modal.querySelector('video,iframe,.recommend,.related') || modal.textContent.length > 500) continue;
      if (!/观看高清流畅视频|打开哔哩哔哩看高清完整版/.test(modal.textContent.replace(/\s/g,''))) continue;
      modal.setAttribute('data-bili-web-replaced', '');
      if (modal.open && modal.close) modal.close();
      else modal.querySelector('button.close,.close-btn,[aria-label="关闭"]')?.click();
    }
    layout();
    if (replaced?.isConnected && space?.isConnected) return;
    const slot = replaced || findSlot(app);
    if (!frame) {
      key = next;
      const params = new URLSearchParams({ p: v.p, autoplay: '1' });
      if (/^av/i.test(v.id)) params.set('aid', v.id.slice(2));
      else params.set('bvid', v.id);
      frame = document.createElement('iframe');
      frame.title = 'Bilibili';
      frame.allow = 'autoplay; fullscreen; picture-in-picture';
      frame.allowFullscreen = true;
      frame.style.cssText = 'position:fixed!important;left:0!important;top:0!important;width:100%!important;height:min(56.25vw,65dvh)!important;display:block!important;border:0;background:black;z-index:2147483000!important';
      frame.src = 'https://player.bilibili.com/player.html?' + params;
      // Keep the player outside the site's preview and Vue render tree.
      document.body.append(frame);
      document.documentElement.classList.add('bili-lite-web-active');
    }
    if (!space?.isConnected) {
      space = document.createElement('div');
      space.style.cssText = 'display:block!important;width:100%;height:min(56.25vw,65dvh)!important;flex:none;pointer-events:none';
      app.prepend(space);
      document.documentElement.classList.add('bili-lite-web-active');
    }
    if (slot && !slot.contains(space)) {
      replaced = slot;
      slot.querySelectorAll('video').forEach(v => v.pause());
      slot.setAttribute('data-bili-web-replaced', '');
    }
  }

  function start() {
    const css = document.createElement('style');
    css.textContent = `[data-bili-preview="scroll"]{position:absolute!important;top:0!important}[data-bili-preview]:not([data-bili-preview="scroll"]),[data-bili-web-replaced]{display:none!important}
      html.bili-lite-web-active .video-natural-search > .fixed-wrapper { display:none!important }
      html.bili-lite-web-active .video-natural-search > .m-video-related.related-margin {
        margin-top:0!important;
        padding-top:0!important;
      }
      html.bili-lite-web-active .m-video-normal > .video-natural-search {
        margin-top:0!important;
        padding-top:0!important;
      }
    `;
    document.head.append(css);
    document.addEventListener('play', e => {
      if (replaced?.contains(e.target)) e.target.pause();
    }, true);
    const observer = new MutationObserver(mount);
    observer.observe(document.body, { childList: true, subtree: true });
    mount();
    window.addEventListener('resize', layout);
    document.addEventListener('load', e => { if (e.target.tagName === 'IMG' && frame) layout(); }, true);
    window.addEventListener('pageshow', mount);
    window.addEventListener('load', mount, {once:true});
    window.addEventListener('popstate', mount);
    window.navigation?.addEventListener('currententrychange', () => requestAnimationFrame(mount));
    // History API fallback for browsers without Navigation API.
    if (!window.navigation) {
      for (const method of ['pushState','replaceState']) {
        const original = history[method];
        history[method] = function(...args) {
          const result = original.apply(this,args);
          requestAnimationFrame(mount);
          return result;
        };
      }
    }
  }
  if (!document.body) document.addEventListener('DOMContentLoaded', start, {once:true});
  else start();
})();
