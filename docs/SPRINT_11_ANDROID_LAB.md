# Laboratório Android — integração familiar isolada

A variante `staging` (ID `br.com.edson.wifilimit.staging`) é um laboratório separado: não atualiza nem substitui o APK local. Somente ela declara INTERNET, permite exclusivamente HTTPS para a API Neon dedicada, tem launcher próprio e não oferece navegador/roteador. Sem credenciais embutidas, cadastro público, dados reais de crianças ou tentativa de impedir desinstalação. Credenciais temporárias devem ser emitidas separadamente; a sessão é volátil, não recuperada automaticamente após morte do processo.

## Entregas
- Entrada consentida com papel confirmado pelo servidor, convite temporário de dupla confirmação, perfis fictícios, associação de vários aparelhos e revogação; leitura periódica e rascunho de regra com envio explícito. Controle de versão por CAS, não apresentar como aplicado antes da confirmação.
- No aparelho consentido, início explícito com permissões Android e aviso permanente. Serviço existente de VPN exclui o próprio UID para comunicação de gestão; não abre navegador no laboratório. O sincronizador usa worker serial e mantém a última regra durante falha de comunicação. Somente consulta autenticada pode confirmar revogação. Parada local sempre disponível. Regras atômicas sem zerar uso, sem bônus local; revisão e sequência salvas antes do relatório. Estado do túnel observado após reconciliação, não inferido de intenção.
- Manifesto empacotado auditado separadamente; testes unitários de regra recebida versus confirmada, revisão antiga, sequência perdida, revogação, indisponibilidade e armazenamento. Build/lint via CI.

## Limites e gates
Este laboratório não é a versão comercial. A entrada recebe tokens temporários emitidos para QA; a API atualmente online tem apenas atores sintéticos de teste cujos tokens foram descartados. Não distribuir APK com funcionalidade remota até emissão segura de novas identidades de teste e validação completa. A UI é de laboratório, sem onboarding comercial; PIN, conta verificada e QR visual de produção seguem pendentes. O vínculo é por aparelho, não cota compartilhada.

Antes de fornecer APK: testar o fluxo real com dois dispositivos/emuladores, incluindo comunicação de gestão durante bloqueio, revogação, retomada e liberação. Confirmar também em Samsung físico, incluindo dados móveis. Não confundir prova do backend ou teste unitário com prova de rede real. A variante local continua sem INTERNET.


## Evidências de 29/12
- [Verificação Android e backend](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52573041655): 141 unitários Android, 45 backend, sem falhas, erros ou skips. Assemble e lint dos dois APKs aprovados (0 erros, 26 avisos e 1 hint); manifestos auditados separadamente.
- [Emulador com API e banco reais descartáveis](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52573041622): 1 cenário completo, sem falhas/erros/skips. Consentimento em duas etapas, três perfis, isolamento entre famílias, publicação/revisão, VPN bloqueia outro UID, canal de gestão comunica durante bloqueio, liberação por nova revisão e revogação remota com liberação. Transporte de fixture restrito ao loopback e presente apenas no APK de teste; HTTPS Neon verificado separadamente na Sprint de infraestrutura.
- Teste físico entre dois Android e identidades temporárias ainda pendentes; não afirmar que a versão comercial ou a conta definitiva estão prontas.

## APK de laboratório entregue em 29/12/2026
- [Download direto, pacote separado](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/ec40c1a4022c1024cce44e1b557bea7f458d4809/downloads/WiFiLimit-v0.9.3-Laboratorio.apk), ID `br.com.edson.wifilimit.staging`, 9.678.804 bytes, SHA-256 `ed833f88b9983aa56e8f215e3003d4a31d2037c5f5145787dace75163f8ad891`. HTTP 200, hash, manifesto, assinatura original e ausência de identidades/helper da fixture conferidos; 141 unitários Android e lint staging 0 erros.
- [Nova configuração de identidades temporárias](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52575014805): só alterados os verificadores e expiração; credenciais do banco preservadas. Chave de implantação Project-scoped revogada e o HTTPS verificado depois. O fluxo completo de API foi testado com atores sintéticos separados e revogados; acessos dos dois testadores adultos verificados sem cadastrar/consentir em nome deles. Expiração em 31/12/2026 às 13h23 (Brasília). Segredos fornecidos apenas em conversa privada, não neste repositório.
- Gate pendente: teste físico em dois aparelhos adultos, consentimento local, bloqueio e liberação/revogação. Não instalar em aparelhos de crianças nesta fase.
