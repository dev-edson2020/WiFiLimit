'use strict';

/**
 * Read-only candidates for the public BR V6 emulator and the observed physical BR V6 build 171225.
 * No network calls, credentials, DOM mutations or device commands.
 * The real firmware/session must be independently verified before any integration.
 */
const hardware = 'TL-WR840N v6 00000006';
const firmware = '0.9.1 3.16 v0001.0 Build 171220 Rel.74012n';
const physicalFirmware = '0.9.1 3.16 v004c.0 Build 171225 Rel.78450n';
const clean = x => typeof x === 'string' ? x.trim() : '';
const mac = x => {
  const v = clean(x).replace(/-/g, ':').toUpperCase();
  if (!/^(?:[0-9A-F]{2}:){5}[0-9A-F]{2}$/.test(v) || v === '00:00:00:00:00:00' ||
      v === 'FF:FF:FF:FF:FF:FF' || (parseInt(v.slice(0, 2), 16) & 1)) return null;
  return v;
};
const ipv4 = x => {
  const v = clean(x);
  return /^(?:0|[1-9][0-9]{0,2})(?:\.(?:0|[1-9][0-9]{0,2})){3}$/.test(v) &&
     v.split('.').every(n => Number(n) <= 255) ? v : null;
};
const name = x => {
  const v = clean(x);
  return v && v.length <= 128 && !/[\x00-\x1f\x7f]/.test(v) ? v : 'Desconhecido';
};
const observed = Object.freeze({
  hardware, firmware, physicalFirmware, mode: 'Roteador',
  dhcpHeader: ['ID', 'Nome de Cliente', 'Endereço MAC', 'IP Atribuído', 'Tempo Conectado'],
  wirelessHeader: ['ID', 'Endereço MAC', 'Status Atual:', 'Pacotes Recebidos', 'Pacotes Enviados', 'SSID'],
  ruleHeader: ['Descrição', 'Host LAN', 'Alvo', 'Horário', 'Regra', 'Status', 'Editar']
});
function sameHeader(actual, expected) {
  return Array.isArray(actual) && actual.length === expected.length && actual.every((v, i) => clean(v) === expected[i]);
}
function readCandidates({status, dhcp, wireless, acl} = {}) {
  const physical = status?.firmware === physicalFirmware;
  const exact = status?.hardware === hardware && (status?.firmware === firmware || physical) && status?.mode === 'Roteador';
  if (!exact) return {modelVerified: false, deviceRead: 'unsupported', clients: [], nativeWrite: false, reason: 'firmware-or-mode-unverified'};
  const dhcpValid = dhcp?.loaded === true && sameHeader(dhcp.header, observed.dhcpHeader) && Array.isArray(dhcp.rows) && dhcp.rows.length <= 512;
  // The physical login, DHCP table and ACL were manually observed; association table still awaits evidence.
  const wifiValid = !physical && wireless?.loaded === true && sameHeader(wireless.header, observed.wirelessHeader) && Array.isArray(wireless.rows) && wireless.rows.length <= 512;
  let partial = !dhcpValid || !wifiValid;
  const clients = new Map();
  const dhcpSeen = new Set(), wifiSeen = new Set(), conflicts = new Set();
  if (dhcpValid) for (const row of dhcp.rows) {
    if (!Array.isArray(row) || row.length !== 5) { partial = true; continue; }
    const id = mac(row[2]); const ip = ipv4(row[3]);
    if (!id || !ip) { partial = true; continue; }
    if (dhcpSeen.has(id)) { partial = true; conflicts.add(id); continue; }
    dhcpSeen.add(id); clients.set(id,{mac:id, name:name(row[1]), ip, online:'unknown', source:'dhcp'});
  }
  if (wifiValid) for (const row of wireless.rows) {
    if (!Array.isArray(row) || row.length !== 6) { partial = true; continue; }
    const id = mac(row[1]);
    if (!id || clean(row[2]) !== 'Associado') { partial = true; continue; }
    if (wifiSeen.has(id)) { partial = true; conflicts.add(id); continue; }
    wifiSeen.add(id);
    const existing = clients.get(id) ?? {mac:id, name:'Desconhecido', ip:null};
    clients.set(id,{...existing, online:'associated', source:existing.ip ? 'dhcp+wireless' : 'wireless'});
  }
  // Ambiguous identity is never silently reconciled or presented as a confirmed target.
  for (const id of conflicts) clients.delete(id);
  const ruleShape = acl?.loaded === true && sameHeader(acl.header, observed.ruleHeader);
  return {
    modelVerified:true, deviceRead:partial?'partial':'read',
    clients:[...clients.values()],
    aclObserved: ruleShape, globalAclEnabled:ruleShape && typeof acl.enabled==='boolean'?acl.enabled:null,
    defaultAllow:ruleShape && typeof acl.defaultAllow==='boolean'?acl.defaultAllow:null,
    nativeWrite:false, reason:physical?'physical-dhcp-and-acl-observed-write-unverified':'physical-firmware-and-write-path-unverified'
  };
}
module.exports={observed, readCandidates};
