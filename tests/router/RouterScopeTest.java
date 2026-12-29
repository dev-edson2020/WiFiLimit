package br.com.edson.wifilimit.router;

public final class RouterScopeTest {
    public static void main(String[] args) {
        if (!RouterScope.supportsCandidate("192.168.1.1")) throw new AssertionError("ZTE candidate");
        for (String gateway : new String[]{null,"192.168.0.1","10.0.0.1","8.8.8.8","192.168.1.1.evil.invalid"})
            if (RouterScope.supportsCandidate(gateway)) throw new AssertionError("unsupported gateway");
        if (!RouterScope.allowed("http://192.168.1.1/") || !RouterScope.allowed("http://192.168.1.1/?p=2"))
            throw new AssertionError("local origin");
        for (String url : new String[]{null,"https://192.168.1.1/","http://192.168.1.1:80/","http://192.168.1.1.evil.invalid/",
            "http://192.168.1.1@evil.invalid/","http://evil.invalid/","file:///data/","http://192.168.1.2/"})
            if (RouterScope.allowed(url)) throw new AssertionError("unexpected allowed origin");
        System.out.println("RouterScope: candidate gateway and exact origin verified.");
    }
}
