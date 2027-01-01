'use strict';

/** Read-only fingerprint of the publicly visible login screen. It intentionally
 * never reads user or password values or triggers the vendor login handler.
 * Hardware/firmware can only be confirmed after authorized authentication.
 */
function probe(doc, expectedOrigin) {
  const result = reason => ({candidate:false, nativeLogin:false, reason});
  try {
    const loc=doc.defaultView.location;
    if (!/^http:\/\/192\.168\.(?:0|1)\.1$/.test(expectedOrigin) ||
        loc.origin !== expectedOrigin || loc.pathname !== '/' || loc.search || loc.hash)
      return result('origin-unverified');
    const visible=e=>e && e.getClientRects().length>0 && doc.defaultView.getComputedStyle(e).visibility==='visible';
    const exactly=selector=>{
      const all=doc.querySelectorAll(selector);
      return all.length===1 && visible(all[0]) ? all[0] : null;
    };
    const model=exactly('#mnum'), title=exactly('#mname');
    if (!model || model.textContent.trim().replace(/\s+/g,' ')!=='Número do Modelo TL-WR840N' ||
        !title || title.textContent.trim().replace(/\s+/g,' ')!=='Roteador Wireless N 300Mbps')
      return result('model-unverified');
    const user=exactly('input#userName[type=text]'), password=exactly('input#pcPassword[type=password]');
    const action=exactly('label#loginBtn'), actionLabel=exactly('span#loginBtnText');
    if (!user || !password || user.disabled || user.readOnly || password.disabled || password.readOnly ||
        !action || !actionLabel || actionLabel.parentElement!==action || actionLabel.textContent.trim()!=='Login' ||
        !(action.hasAttribute('onclick')||actionLabel.hasAttribute('onclick')))
      return result('form-unverified');
    const inputs=Array.from(doc.querySelectorAll('input:not([type=hidden]),select,textarea')).filter(visible);
    if (inputs.length!==2 || !inputs.includes(user) || !inputs.includes(password)) return result('extra-inputs');
    const challenge= '[id*="captcha" i],[name*="captcha" i],[class*="captcha" i],'+
      '[id*="challenge" i],[name*="otp" i],[id*="otp" i],[autocomplete="one-time-code"],[alt*="captcha" i]';
    if (Array.from(doc.querySelectorAll(challenge)).some(visible)) return result('challenge-present');
    const frames=Array.from(doc.querySelectorAll('iframe,frame')).filter(visible);
    if (frames.length>1) return result('additional-frame');
    for(const frame of frames) {
      const source=new URL(frame.getAttribute('src')||'',loc.href);
      if (source.origin!==expectedOrigin || source.pathname!=='/qr.htm' || source.search || source.hash)
        return result('unexpected-frame');
      const contents=frame.contentDocument;
      if (!contents || !contents.body || contents.location.origin!==expectedOrigin ||
          contents.location.pathname!=='/qr.htm' || contents.querySelector('input,select,textarea,button,iframe,frame,'+challenge))
        return result('frame-unverified');
    }
    return {candidate:true,nativeLogin:false,reason:'login-shape-observed-firmware-not-confirmed'};
  } catch (_) { return result('probe-unavailable'); }
}
module.exports={probe};
