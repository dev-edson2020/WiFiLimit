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
- monitor/: estado da rede física, cota/horários/histórico em armazenamento privado, serviço em primeiro plano e adaptador da VPN consentida.
- security/: PIN do responsável, derivação PBKDF2, limitação de tentativas e credencial local versionada.
- ui/dashboard/: navegação Início/Limites/Rede/Ajustes, modo supervisionado local e ações autenticadas.
- domain/family/: contrato puro do futuro pareamento/vínculo e revisão de regras; não conectado ao Android.
- backend/family/: protótipo PostgreSQL/RLS, HTTP e transporte servidor/cliente, testes em PGlite/loopback, sem implantação.
- web/: prévia responsiva estática, dados simulados.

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

## ADR-004 — Separar decisão, confirmação e interface
A decisão de bloquear só é enviada ao adaptador VPN quando regras locais solicitam e o Wi-Fi físico está verificável. Estado de túnel confirmado é distinto de intenção. O modo supervisionado limita a interface, não é gestão do Android. O backend remoto será dedicado, com identidade autenticada, consentimento mútuo, revisão monotônica e confirmação explícita do aparelho.

## ADR-005 — Dois modos no Android (prévia de laboratório)
- A entrada permite escolher Wi-Fi de casa (roteador) ou controle familiar (qualquer Wi-Fi). Na versão de laboratório, a opção roteador apenas identifica o gateway privado fornecido pelo Android e abre voluntariamente o painel original em um navegador externo; não autentica, não modifica regras, nem declara compatibilidade. O conector ZTE será implementado em etapa isolada e validado no firmware real.
- A identidade familiar continua derivada do servidor, sem escolher permissões somente pela tela. O consentimento explícito do aparelho e a autorização de VPN permanecem obrigatórios; o botão de parada local permanece visível.
- O painel usa estados de apresentação derivados da confirmação real e oculta o tempo remoto quando desatualizado. A pausa manual usa o componente PureToggle e envia revisões ao servidor; nenhum estado livre/bloqueado é inferido da intenção. Limite, perfil e desvinculação ficam sob demanda em diálogo.
- O modo supervisionado usa o mesmo aro de cota aprovado. O convite completo é validado localmente antes do envio; botão Colar convite, erros claros e estado de aceite pendente evitam recopiá-lo inadvertidamente.
