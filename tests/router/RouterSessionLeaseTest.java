package br.com.edson.wifilimit.router;

public class RouterSessionLeaseTest {
    static void check(boolean ok,String label) {
        if (!ok) throw new AssertionError(label);
        System.out.println("OK "+label);
    }
    public static void main(String[] args) {
        RouterSessionLease lease = new RouterSessionLease();
        check(!lease.matches(21,null,1000),"processo novo não reutiliza cookies sem confirmação");
        lease.confirm(21,null,1000);
        check(lease.matches(21,null,2000),"Voltar e reabrir na mesma rede lógica conserva sessão");
        check(!lease.matches(22,null,2000),"rede diferente nunca reutiliza sessão");
        check(!lease.matches(21,"ap",2000),"mudança de identificação exige nova verificação");
        check(!lease.matches(21,null,999),"relógio regressivo não concede sessão");
        check(!lease.matches(21,null,1000+30*60_000L+1),"sessão inativa além da janela não reutilizada");
        lease.confirm(21,"ap-a",3000);
        check(lease.matches(21,"ap-a",4000),"mesmo AP autorizado reutiliza sessão");
        check(!lease.matches(21,"ap-b",4000),"AP diferente mesmo handle não reutiliza sessão");
        check(!lease.matches(21,null,4000),"perda de identificação não reutiliza sessão");
        lease.clear();
        check(!lease.matches(21,"ap-a",4000),"Sair ou troca de rede invalida a permissão");
        lease.confirm(-1,"ap-a",4000);
        check(!lease.matches(-1,"ap-a",4001),"handle inválido não concede sessão");
    }
}
