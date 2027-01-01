'use strict';
const {test}=require('node:test');
const assert=require('node:assert/strict');
const {JSDOM}=require('jsdom');
const {probe}=require('./tplink_wr840n_v6_login.cjs');
const origin='http://192.168.1.1';
const html='<div id="mname">Roteador Wireless N 300Mbps</div><div id="mnum">Número do Modelo TL-WR840N</div><input type="text" id="userName"><input type="password" id="pcPassword"><label id="loginBtn" onclick="doLogin()"><span id="loginBtnText">Login</span></label>';
function page(extra='',url=origin+'/'){
  const w=new JSDOM(html+extra,{url}).window;
  w.Element.prototype.getClientRects=function(){return this.closest('[hidden]')?[]:[{}]};
  return w.document;
}
test('recognizes the observed structure without reading field values or clicking',()=>{
  const d=page();for(const el of d.querySelectorAll('input'))Object.defineProperty(el,'value',{get(){throw Error('must not read')},set(){throw Error('must not write')}});
  d.querySelector('#loginBtn').click=()=>{throw Error('must not click')};
  assert.deepEqual(probe(d,origin),{candidate:true,nativeLogin:false,reason:'login-shape-observed-firmware-not-confirmed'});
});
test('rejects other origin and changed path',()=>{for(const u of ['http://192.168.1.1.example/','http://192.168.0.1/','http://192.168.1.1/another.htm'])assert.equal(probe(page('',u),origin).candidate,false)});
test('rejects different or duplicated model and fields',()=>{const a=page();a.getElementById('mnum').textContent='Número do Modelo TL-WR841N v7';assert.equal(probe(a,origin).candidate,false);assert.equal(probe(page('<input id="userName" type="text">'),origin).candidate,false)});
test('extra visible input or challenge fails closed',()=>{for(const e of ['<input type="number">','<div id="captcha">Challenge</div>','<input autocomplete="one-time-code">'])assert.equal(probe(page(e),origin).candidate,false)});
test('cross-origin or additional frame fails closed',()=>{for(const e of ['<iframe src="https://example.com/"></iframe>','<iframe src="/qr.htm"></iframe><iframe src="/other.htm"></iframe>'])assert.equal(probe(page(e),origin).candidate,false)});
test('same-origin QR information frame is allowed only after visible structure is verified',()=>{
  const d=page('<iframe src="/qr.htm"></iframe>');const frame=d.querySelector('iframe');
  const info=new JSDOM('<a href="https://www.tp-link.com/">App</a>',{url:origin+'/qr.htm'}).window.document;
  Object.defineProperty(frame,'contentDocument',{get(){return info}});
  assert.equal(probe(d,origin).candidate,true);
  info.body.insertAdjacentHTML('beforeend','<input type="password">');
  assert.equal(probe(d,origin).candidate,false);
});
test('unknown or inaccessible information frame does not activate native login',()=>{const d=page('<iframe src="/qr.htm"></iframe>');Object.defineProperty(d.querySelector('iframe'),'contentDocument',{get(){throw Error('not accessible')}});const res=probe(d,origin);assert.equal(res.candidate,false);assert.equal(res.nativeLogin,false)});
