"""Sign an already verified, unsigned commercial candidate outside CI.

The key and password files must be supplied from private storage. Nothing
uploads, prints passwords, accesses a network or overwrites an APK.
"""
from __future__ import annotations

import argparse
import hashlib
import re
import ssl
import subprocess
import tempfile
import zipfile
from pathlib import Path

def sha256_file(path: Path) -> str:
    with path.open('rb') as stream:
        return hashlib.file_digest(stream,'sha256').hexdigest()

def signature_entry(name: str) -> bool:
    upper=name.upper()
    return upper=='META-INF/MANIFEST.MF' or (upper.startswith('META-INF/') and upper.endswith(('.SF','.RSA','.DSA','.EC')))

def payload(path: Path) -> dict[str,str]:
    with zipfile.ZipFile(path) as archive:
        files=[i.filename for i in archive.infolist() if not i.is_dir() and not signature_entry(i.filename)]
        if len(set(files))!=len(files) or archive.testzip() is not None:
            raise ValueError('Duplicate or invalid APK payload')
        return {name:hashlib.sha256(archive.read(name)).hexdigest() for name in files}

def validate_private_file(path: Path) -> None:
    if not path.is_file() or path.is_symlink() or path.stat().st_mode&0o077:
        raise ValueError('Signing key/password must be regular private files (0600)')

def run(*args: str, capture=False) -> str:
    result=subprocess.run(args,check=True,text=True,capture_output=capture)
    return result.stdout if capture else ''

def sign(args) -> None:
    unsigned,output,key,password,certificate=(p.resolve() for p in (args.unsigned,args.output,args.keystore,args.pass_file,args.certificate))
    if output.exists() or not output.parent.is_dir() or output.suffix!='.apk':raise ValueError('Output must be a new APK in an existing directory')
    if not unsigned.is_file() or sha256_file(unsigned).lower()!=args.sha256.lower():raise ValueError('Unsigned APK SHA-256 does not match the verified artifact')
    validate_private_file(key);validate_private_file(password)
    expected_cert=hashlib.sha256(ssl.PEM_cert_to_DER_cert(certificate.read_text())).hexdigest()
    key_cert=subprocess.check_output(['keytool','-exportcert','-rfc','-alias',args.alias,'-keystore',str(key),
                                      '-storetype','PKCS12','-storepass:file',str(password)],text=True)
    if hashlib.sha256(ssl.PEM_cert_to_DER_cert(key_cert)).hexdigest()!=expected_cert:
        raise ValueError('Supplied signing certificate does not match the keystore')
    tools=args.build_tools.resolve()
    guard=Path(__file__).with_name('verify_debug_manifest.py')
    run('python3',str(guard),'--commercial','--aapt',str(tools/'aapt'),'--apk',str(unsigned))
    with zipfile.ZipFile(unsigned) as archive:
        if any(signature_entry(n) for n in archive.namelist()):raise ValueError('Unexpected pre-existing JAR signature')
    if subprocess.run([str(tools/'apksigner'),'verify',str(unsigned)],capture_output=True).returncode==0:
        raise ValueError('Expected an unsigned candidate')
    original=payload(unsigned)
    with tempfile.TemporaryDirectory(prefix='wfl-sign-',dir=output.parent) as work:
        aligned=Path(work)/'aligned.apk';signed=Path(work)/'signed.apk'
        run(str(tools/'zipalign'),'-P','16','-f','4',str(unsigned),str(aligned))
        run(str(tools/'apksigner'),'sign','--ks',str(key),'--ks-key-alias',args.alias,
            '--ks-pass','file:'+str(password),'--key-pass','file:'+str(password),'--out',str(signed),str(aligned))
        verification=run(str(tools/'apksigner'),'verify','--verbose','--print-certs',str(signed),capture=True)
        certs=re.findall(r'(?im)^Signer #\d+ certificate SHA-256 digest:\s*([a-f0-9:]+)',verification)
        if [v.replace(':','').lower() for v in certs]!=[expected_cert.lower()]:
            raise ValueError('Unexpected APK signer')
        run(str(tools/'zipalign'),'-c','-P','16','4',str(signed))
        run('python3',str(guard),'--commercial','--aapt',str(tools/'aapt'),'--apk',str(signed))
        if payload(signed)!=original:raise ValueError('Signed and verified unsigned payloads differ')
        with output.open('xb') as stream:
            stream.write(signed.read_bytes())
        output.chmod(0o600)
    print('Signed package verified; no payload changed.')
    print('Public certificate SHA-256:',expected_cert)
    print('Signed APK SHA-256:',sha256_file(output))

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    for option in ('unsigned','output','build-tools','keystore','pass-file','certificate'):
        p.add_argument('--'+option,type=Path,required=True)
    p.add_argument('--sha256',required=True)
    p.add_argument('--alias',default='wifilimit-release')
    sign(p.parse_args())
