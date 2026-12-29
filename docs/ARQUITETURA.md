# Arquitetura e decisões

## ADR-001 — Android nativo
- Kotlin, Jetpack Compose Material 3, JDK 17, Gradle wrapper 8.13, AGP 8.13.2.
- API mínima 26; compile/target SDK 36 para manter compatibilidade com a política Google Play consultada no início do projeto.
- Um módulo app inicialmente, separado por responsabilidade; extração de módulos quando houver necessidade mensurável.
- Identidade inicial br.com.edson.wifilimit (debug com sufixo .debug). Conferir disponibilidade e decidir definitivamente antes da publicação.
- Fluxo unidirecional: eventos -> ViewModel -> estado imutável -> UI. Domínio independente do Android e testável.

## Estrutura
- domain/: regra pura da cota, observações de rede/uso e decisões.
- ui/: apresentação, tema Stitch, dashboard e ViewModel.
- data/: futuramente armazenamento local, relógio e repositório, sem servidores no MVP.
- protection/: futuramente serviço em primeiro plano e adaptador de bloqueio, separado da lógica da cota.

## ADR-002 — Gate de confiabilidade do bloqueio
O protótipo independente Limite Wi-Fi 0.1.1 serve apenas como referência de aprendizado. Novo projeto, código novo. Validar VPN local, mudança de rede e teardown explícito no Samsung antes de habilitar a função. Não usar always-on/lockdown no MVP experimental; não tentar impedir configurações do sistema ou ocultar serviços. Botão só confirma após aplicação real.

## ADR-003 — Privacidade e distribuição
Não logar tráfego, não coletar mensagens, não armazenar senhas de roteador, não expor chaves de assinatura. Usar chave de produção reservada a uma etapa de lançamento; atual APK debug é apenas interno. Consultar requisitos Google Play VpnService, transparência, dados e classificação parental antes da distribuição.

Referências oficiais:
- https://developer.android.com/topic/architecture/recommendations
- https://developer.android.com/build/releases/about-agp
- https://developer.android.com/develop/ui/compose/bom
- https://support.google.com/googleplay/android-developer/answer/11926878
- https://support.google.com/googleplay/android-developer/answer/12564964
