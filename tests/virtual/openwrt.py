"""Only anonymous socket pairs between ephemeral guests. No host network adapter."""
import os, socket, subprocess, time, select, re

guests = []
def launch(n, links):
    args = ['qemu-system-x86_64','-accel','tcg','-m','192','-display','none',
            '-nodefaults','-serial','stdio','-no-reboot','-nic','none',
            '-drive','file=disk,format=raw,snapshot=on,if=ide']
    if os.getenv('BIOS'):
        args += ['-bios', os.environ['BIOS']]
    for j, sock in enumerate(links):
        args += ['-netdev',f'socket,id=n{j},fd={sock.fileno()}','-device',
                 f'virtio-net-pci,netdev=n{j},romfile=,mac=52:54:00:12:0{n}:0{j}']
    p = subprocess.Popen(args, pass_fds=[s.fileno() for s in links],
                         stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    guests.append(p)
    return p

def until(p,pattern,seconds=25):
    buf = b''
    end = time.monotonic()+seconds
    while time.monotonic()<end:
        if not select.select([p.stdout],[],[],1)[0]:
            continue
        data=os.read(p.stdout.fileno(),8192)
        if not data:
            break
        buf=(buf+data)[-4096:]
        if re.search(pattern,buf):
            return buf.decode(errors='replace')
    raise RuntimeError(buf[-420:])

def run(p,cmd):
    p.stdin.write((cmd+"; echo LAB_DONE:$?\n").encode())
    p.stdin.flush()
    out=until(p,rb'LAB_DONE:\d+')
    if 'LAB_DONE:0' not in out:
        raise RuntimeError(out[-500:])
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
        until(p,b'Please press Enter',100)
        p.stdin.write(b'\n')
        p.stdin.flush()
    for p in guests:
        until(p,rb'root@OpenWrt:[^#]*#',60)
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
