// AdBlock Browser - logika homepage dan cosmetic filtering.
(function () {
  // Kode homepage hanya jalan di halaman lokal (file://).
  if (location.protocol === 'file:') {
    var input = document.querySelector('input[name="q"]');
    if (input) {
      input.focus();
    }
  }
})();

// Sembunyikan elemen iklan yang lolos dari pemblokiran request.
// PENTING: fungsi ini HANYA menyembunyikan elemen, TIDAK dihitung
// sebagai request yang diblokir. Penghitung badge hanya naik di Java
// lewat WebViewClient.shouldInterceptRequest().
function adblockCosmetic() {
  var selectors = [
    'ins.adsbygoogle',
    '[id^="google_ads"]',
    '[id*="ad-banner"]',
    '[class*="ad-banner"]',
    '[id^="div-gpt-ad"]',
    '[class*="gpt-ad"]',
    'iframe[src*="doubleclick.net"]',
    'iframe[src*="googlesyndication.com"]',
    '[id*="taboola"]',
    '[class*="taboola"]',
    '[id*="outbrain"]',
    '[class*="outbrain"]',
    '[aria-label*="Iklan"]',
    '[aria-label*="Advertisement"]',
    '.ads',
    '#ads'
  ];
  try {
    var els = document.querySelectorAll(selectors.join(','));
    for (var i = 0; i < els.length; i++) {
      els[i].style.display = 'none';
    }
  } catch (e) {
    // Abaikan kalau halaman tidak mengizinkan query.
  }
  // Ulangi sekali setelah 2 detik untuk iklan yang dimuat belakangan.
  setTimeout(function () {
    try {
      var els2 = document.querySelectorAll(selectors.join(','));
      for (var j = 0; j < els2.length; j++) {
        els2[j].style.display = 'none';
      }
    } catch (e2) {
      // Abaikan.
    }
  }, 2000);
}
