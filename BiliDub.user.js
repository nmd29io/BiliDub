// ==UserScript==
// @name         BiliDub – Mở trong app
// @namespace    io.nmd29.bilidub
// @version      0.4.1
// @description  Mở video Bilibili hiện tại trong ứng dụng BiliDub.
// @match        https://www.bilibili.com/video/*
// @match        https://m.bilibili.com/video/*
// @match        https://bilibili.com/video/*
// @match        https://www.bilibili.com/*/video/*
// @match        https://m.bilibili.com/*/video/*
// @match        https://bilibili.com/*/video/*
// @match        https://www.bilibili.com/bangumi/play/*
// @match        https://m.bilibili.com/bangumi/play/*
// @match        https://bilibili.com/bangumi/play/*
// @grant        GM_registerMenuCommand
// @run-at       document-idle
// ==/UserScript==
(() => {
  'use strict';
  GM_registerMenuCommand('Mở bằng BiliDub', () => {
    const url = new URL(location.href);
    const pgc = /^\/bangumi\/play\/(?:ss|ep)[1-9][0-9]{0,19}\/?$/.test(url.pathname);
    if (!['www.bilibili.com', 'm.bilibili.com', 'bilibili.com'].includes(url.hostname) ||
        !pgc && !/^\/(?:[a-z]{2}(?:-[A-Za-z]{2})?\/)?video\/(BV[0-9A-Za-z]{10}|av[0-9]{1,20})\/?$/.test(url.pathname)) {
      alert('Chưa mở video Bilibili hợp lệ.');
      return;
    }
    const part = url.searchParams.get('p');
    const target = new URL('https://www.bilibili.com' + url.pathname.replace(/^\/[a-z]{2}(?:-[A-Za-z]{2})?\/video\//, '/video/'));
    if (!pgc && part !== null) {
      if (!/^[1-9][0-9]{0,5}$/.test(part) || url.searchParams.getAll('p').length !== 1) {
        alert('Phần video không hợp lệ.');
        return;
      }
      target.searchParams.set('p', part);
    }
    location.href = 'intent://video?url=' + encodeURIComponent(target.href) +
      '#Intent;scheme=bilidub;package=io.nmd29.bilidub;end';
  });
})();
