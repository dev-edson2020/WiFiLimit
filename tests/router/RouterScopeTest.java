package br.com.edson.wifilimit.router;
import java.util.Arrays;
import java.util.Collections;
public final class RouterScopeTest {
 public static void main(String[] args) {
  String a="192.168.1.1", b="192.168.0.1";
  for(String ip:new String[]{a,b}) {
   if(!RouterScope.supportsCandidate(ip)||!ip.equals(RouterScope.chooseGateway(Arrays.asList(ip,ip)))) throw new AssertionError("valid candidate");
   if(!RouterScope.allowed("http://"+ip+"/",ip)) throw new AssertionError("pinned address");
   for(String bad:new String[]{"https://"+ip+"/","http://"+ip+":80/","http://"+ip+".evil.invalid/","http://"+ip+"@evil.invalid/","file:///data/","http://8.8.8.8/"})
    if(RouterScope.allowed(bad,ip))throw new AssertionError("foreign URL");
  }
  if(RouterScope.allowed("http://"+b+"/",a)||RouterScope.allowed("http://"+a+"/",b))throw new AssertionError("cross-router navigation");
  for(String ip:new String[]{null,"10.0.0.1","192.168.1.2","8.8.8.8","192.168.1.1.evil.invalid"})
   if(RouterScope.supportsCandidate(ip)||RouterScope.chooseGateway(Collections.singletonList(ip))!=null)throw new AssertionError("unsupported gateway");
  if(RouterScope.chooseGateway(Arrays.asList(a,b))!=null||RouterScope.chooseGateway(Arrays.asList(a,"10.0.0.1"))!=null)throw new AssertionError("ambiguous default gateway");
  if(RouterScope.leaseIdentity(a,null).equals(RouterScope.leaseIdentity(b,null))||RouterScope.leaseIdentity(a,"fixture").equals(RouterScope.leaseIdentity(b,"fixture")))throw new AssertionError("cross-gateway session");
  System.out.println("RouterScope: both candidates scoped to one verified gateway; no cross-router navigation, ambiguous routes or cookie reuse.");
 }
}