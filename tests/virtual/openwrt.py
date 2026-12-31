"""Only anonymous socket pairs between ephemeral guests. No host network adapter."""
import os, socket, subprocess, time, re, threading, uuid

guests = []
class Console:
    def __init__(self,p):
        self.p=p
        self.buf=b''
        self.cv=threading.Condition()
        threading.Thread(target=self.read,daemon=True).start()
    def read(self):
        while True:
            data=os.read(self.p.stdout.fileno(),8192)
            with self.cv:
                if not data:
                    self.cv.notify_all()
                    return
                self.buf+=data
                self.cv.notify_all()
    def wait(self,pattern,seconds):
        end=time.monotonic()+seconds
        with self.cv:
            while True:
                m=re.search(pattern,self.buf)
                if m:
                    result=self.buf[:m.end()]
                    self.buf=self.buf[m.end():]
                    return result.decode(errors='replace')
                remaining=end-time.monotonic()
                if remaining<=0 or self.p.poll() is not None:
                    raise RuntimeError(self.buf[-1600:])
                self.cv.wait(min(remaining,0.5))
consoles={}
def launch(n, links):
    args = ['qemu-system-x86_64','-accel','tcg','-m','192','-display','none',
            '-nodefaults','-serial','stdio','-no-reboot','-nic','none',
            '-drive','file=disk,format=raw,snapshot=on,if=ide']
    if os.getenv('QEMU_DATA'):
        args += ['-L',os.environ['QEMU_DATA']]
    if os.getenv('BIOS'):
        args += ['-bios', os.environ['BIOS']]
    for j, sock in enumerate(links):
        args += ['-netdev',f'socket,id=n{j},fd={sock.fileno()}','-device',
                 f'virtio-net-pci,netdev=n{j},romfile=,mac=52:54:00:12:0{n}:0{j}']
    p = subprocess.Popen(args, pass_fds=[s.fileno() for s in links],
                         stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    guests.append(p)
    consoles[p]=Console(p)
    return p

def until(p,pattern,seconds=25):
    return consoles[p].wait(pattern,seconds)

def send(p,cmd):
    p.stdin.write((cmd+'\n').encode())
    p.stdin.flush()

def run(p,cmd,seconds=45):
    # Anchored random completion tag prevents terminal echo and boot chatter from
    # being mistaken for a completed command.
    tag='WFLAB_'+uuid.uuid4().hex
    send(p,cmd+'; printf "\\n'+tag+':%s\\n" "$?"')
    out=until(p,rb'(?m)^'+tag.encode()+rb':\d+\r?$',seconds)
    if not re.search(r'(?m)^'+tag+r':0\r?$',out):
        raise RuntimeError(out[-1000:])
    return out

def fetch(p,expected):
    result=run(p,"if wget -q -T 3 -O - http://198.51.100.2:8080/probe; then echo HTTP_OK; else echo HTTP_FAILED; fi")
    ok='payload42' in result
    assert ok==expected,result[-250:]
    print('guest',guests.index(p),'HTTP',ok)

try:
    edges=[socket.socketpair() for _ in range(3)]
    r=launch(0,[a for a,b in edges])
    child,adult,server=[launch(i+1,[b]) for i,(a,b) in enumerate(edges)]
    for pair in edges:
        for s in pair:
            s.close()
    for p in guests:
        until(p,b'Please press Enter',150)
        # Wait for console activation after the message; continuously draining
        # every guest prevents QEMU from blocking on full stdout pipes.
        send(p,'')
    for p in guests:
        for attempt in range(6):
            send(p,'')
            try:
                print('console ready',guests.index(p),run(p,'true',15)[-120:],flush=True)
                break
            except RuntimeError:
                if attempt==5:
                    raise
        run(p,'echo 1 >/proc/sys/kernel/printk')
    # Let factory init finish before detaching the virtual LAN bridge.
    time.sleep(20)
    for p in guests:
        run(p,'ubus -t 10 wait_for network')
        run(p,'/etc/init.d/firewall stop; /etc/init.d/network stop; sleep 1; ip link set eth0 up')
    for i,p in enumerate([child,adult,server]):
        net=['192.0.2','203.0.113','198.51.100'][i]
        run(r,f'ip link set eth{i} up && ip addr add {net}.1/24 dev eth{i}')
        run(p,f'ip addr add {net}.2/24 dev eth0 && ip route add default via {net}.1')
    # Clear only volatile factory rules in these standalone, physically disconnected guests.
    for p in guests:
        run(p,'nft flush ruleset')
        print(run(p,'ip route show; ip -br link 2>/dev/null || ip link show')[-850:])
    run(r,"echo 1 >/proc/sys/net/ipv4/ip_forward && nft add table inet lab && nft 'add chain inet lab wfl_filter { type filter hook forward priority 0; policy accept; }'")
    run(server,'mkdir -p /tmp/site && echo payload42 >/tmp/site/probe && uhttpd -p 198.51.100.2:8080 -h /tmp/site && sleep 1')
    for p in guests:
        print(run(p,'nft list tables; ping -c 1 -W 2 198.51.100.2 || echo unreachable')[-300:])
    print(run(server,'netstat -lnt')[-380:])
    fetch(child,True)
    fetch(adult,True)
    run(r,'nft add rule inet lab wfl_filter ip saddr 192.0.2.2 ip daddr 198.51.100.2 tcp dport 8080 counter drop')
    fetch(child,False)
    fetch(adult,True)
    assert re.search(r'packets [1-9]',run(r,'nft list chain inet lab wfl_filter'))
    run(r,'nft flush chain inet lab wfl_filter')
    fetch(child,True)
    fetch(adult,True)
    print('PASS OpenWrt IPv4 selective deny and restore')
finally:
    for p in guests:
        p.terminate()
    for p in guests:
        p.wait(timeout=5)
