// ==UserScript==
// @name         BiliDub – Mở Web công khai
// @namespace    io.nmd29.bilidub
// @version      0.1.0
// @description  Chuyển trang web công khai sang bộ phát hiện media của BiliDub.
// @match        https://*/*
// @noframes
// @grant        GM_registerMenuCommand
// @run-at       document-idle
// ==/UserScript==
(() => {
  'use strict';
  // No fetch/XHR hooks, response interception, credentials, request headers or automatic launch.
  if (window.top !== window.self) return;
  GM_registerMenuCommand('Mở trang công khai bằng BiliDub', () => {
    const url = new URL(location.href);
    if (url.protocol !== 'https:' || url.username || url.password || url.port ||
        !url.hostname.includes('.') || /(?:^|\.)(?:localhost|local)$|^[\d.]+$/.test(url.hostname)) {
      alert('Trang HTTPS công khai không hợp lệ.');
      return;
    }
    // Query-based pages can be opened manually using the app's existing public URL validation.
    if (url.search) {
      alert('Trang có tham số URL. Hãy mở bằng chức năng nhập URL của BiliDub nếu đây là trang công khai.');
      return;
    }
    url.hash = '';
    location.href = 'intent://video?url=' + encodeURIComponent(url.href) +
      '#Intent;scheme=bilidub;package=io.nmd29.bilidub;end';
  });
})();
