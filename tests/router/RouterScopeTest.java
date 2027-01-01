package br.com.edson.wifilimit.router;
import java.util.Arrays;
import java.util.Collections;
import br.com.edson.wifilimit.domain.GatewayDiscovery;
public final class RouterScopeTest {
 public static void main(String[] args) {
  String[] candidates={"192.168.1.1","192.168.0.1","192.168.100.1","10.0.0.1","10.54.80.253","172.16.42.1","172.31.255.254"};
  for(String ip:candidates) {
   if(!GatewayDiscovery.privateIpv4(ip)||!ip.equals(RouterScope.chooseGateway(Arrays.asList(ip,ip)))) throw new AssertionError("valid gateway");
   if(!RouterScope.supportsCandidate(ip,true)||RouterScope.supportsCandidate(ip,false))throw new AssertionError("transport policy, not IP, decides accessibility");
   if(!RouterScope.allowed("http://"+ip+"/",ip))throw new AssertionError("pinned address");
   for(String bad:new String[]{"https://"+ip+"/","http://"+ip+":80/","http://"+ip+".evil.invalid/","http://"+ip+"@evil.invalid/","file:///data/","http://8.8.8.8/"})
    if(RouterScope.allowed(bad,ip)) throw new AssertionError("foreign URL");
  }
  for(String ip:new String[]{null,"","8.8.8.8","192.168.1.1.evil.invalid","127.0.0.1","169.254.1.1","172.32.0.1","192.168.100.999","010.0.0.1","192.168.01.1"})
   if(RouterScope.supportsCandidate(ip,true)||RouterScope.chooseGateway(Collections.singletonList(ip))!=null) throw new AssertionError("invalid or public gateway");
  String a=candidates[0],b=candidates[2];
  if(RouterScope.allowed("http://"+b+"/",a)||RouterScope.allowed("http://"+a+"/",b))throw new AssertionError("cross-router navigation");
  if(RouterScope.chooseGateway(Arrays.asList(a,b))!=null||RouterScope.chooseGateway(Arrays.asList(a,"8.8.8.8"))!=null)throw new AssertionError("ambiguous default gateway");
  if(RouterScope.leaseIdentity(a,null).equals(RouterScope.leaseIdentity(b,null))||RouterScope.leaseIdentity(a,"fixture").equals(RouterScope.leaseIdentity(b,"fixture")))throw new AssertionError("cross-gateway session");
  System.out.println("RouterScope: seven private examples discovered, no fixed IP dependency, platform policy respected, public and ambiguous addresses rejected.");
 }
}
