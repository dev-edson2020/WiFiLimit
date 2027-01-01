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

## ADR-006 — Adaptadores de roteador (Android)
- A detecção genérica lê o gateway IPv4 privado fornecido pelo Android, sem varrer portas, sem enumerar vizinhos e sem inferir fabricante pelo IP.
- Primeiro adaptador: ZTE F670L, firmware V9.0.11P3N10, endereço local 192.168.1.1. O endereço é apenas um candidato; login é o painel oficial e a identificação é conferida pelo rodapé após autenticação. Outros gateways continuam acessíveis pelo painel original externo, sem prometer compatibilidade. Futuras marcas usam adaptadores isolados e testes de firmware.
- Reaproveitamento revisado e isolado do controlador autoral Controle dos Pais, referência a748ac0f: leitura dinâmica de regras, referências temporárias por vínculo e política, escrita única por Aplicar e releitura pelo menu. Nenhum nome de aparelho fixo, senha, sessão ou instalação existente foi copiada. Regra ligada não é sinônimo de internet bloqueada: horários e ação do firmware continuam válidos. Filtros e identidade ambígua são apenas leitura.
- Atividade interna do modo laboratório em processo :router; WebView sem ponte JavaScript externa, arquivos, conteúdo local, geolocalização ou navegação fora da origem HTTP exata. Configuração de segurança excetua somente o host 192.168.1.1; restante do tráfego permanece HTTPS. A rede ativa é fixada à sessão e revalidada antes de operar; mudança de rede cancela operações e descarta sessão. Cookies isolados e removidos antes de nova sessão. Nenhuma informação de roteador é enviada ao backend familiar.
- Login persistente opcional: criptografia AES-GCM Android Keystore, identidade derivada do Wi-Fi autorizado (SSID/BSSID não persistidos em claro), permissão de localização precisa solicitada apenas se o adulto tocar Entrar e lembrar senha, sem solicitar localização geográfica nem enviá-la ao servidor. Credencial só salva após autenticação confirmada; tentativa automática única por desafio conhecido. Sem a permissão há login manual normal. Esquecer login apaga o cofre.
- Painel Pure Neon usa o mesmo PureToggle do controle familiar, estado pendente separado do estado confirmado. O modo Gerenciar regras exibe o painel oficial para o responsável criar ou editar manualmente uma regra ainda não cadastrada; voltar aos cards obriga releitura. Não automatiza criação/exclusão ou alteração de horários sem validação adicional.
- Testes sintéticos DOM, sessão e origem; prova WebView Android usa HTML inline sem acessar roteador físico. A integração em firmware real e a interrupção de tráfego em aparelho próprio seguem como gate antes de afirmar compatibilidade comercial.

- Sessão do roteador: Voltar preserva cookies existentes apenas no processo isolado, por até 30 minutos desde leitura autenticada, na mesma rede lógica e mesma identidade de Wi-Fi quando disponível. Na próxima abertura o painel deve confirmar novamente modelo/firmware e regras. Mudança de rede, expiração, novo processo e Sair invalidam o reaproveitamento; cookies são limpos antes de abrir em nova conexão. Sair suspende o login automático daquele Wi-Fi até autenticação deliberada; Esquecer login elimina o cofre. A política de sessão do próprio roteador continua valendo.

- A partir de 0.10.1, o acesso ao roteador usa formulário nativo Pure Neon. Uma sondagem sem ler valores exige origem exata, campo de usuário, senha e ação de envio inequívocos. Campos adicionais, desafios, frames e origem não reconhecida acionam fallback visível do painel oficial, sem contornar verificações. Só o toque explícito em Entrar envia os dados digitados ao formulário oficial, com armazenamento opcional solicitado no mesmo fluxo e confirmado apenas após leitura autenticada; login automático segue limitado ao Wi-Fi identificado e desafio conhecido. Se a permissão de localização precisa for negada, login manual continua sem armazenamento. Estado de teste de espelhamento é volátil e opt-in no Laboratório; entrada e formulário nativo vazio podem ser capturados, mas foco/texto em campo privado ativa captura protegida e telas de credencial/convite familiar permanecem protegidas. Nenhuma alteração na origem, escopo de rede ou transporte de regras.

- Espelhamento de teste em 0.10.3: opção voluntária e volátil permite visualizar a entrada e telas familiares não portadoras de segredos. Antes de focar/digitar credenciais ou código, durante autenticação e enquanto existe convite emitido, a janela fica protegida. Não houve mudança na autenticação, autorização, VPN ou escopo do roteador. Exibição real no Vincular ao Celular deve ser retestada.

## ADR — candidato comercial isolado (31/12/2026)
- Variante `commercial` experimental habilitada explicitamente com `wifiCommercialCandidate=true`, origem HTTPS, audiência OAuth e sessão protegida. Usa o identificador base `br.com.edson.wifilimit` (sem sufixos), separado das instalações DEV e Laboratório. Reutiliza as telas e os adaptadores aprovados; manifesto próprio, não depurável, sem backup, com processo do roteador não exportado e exceção HTTP exata já revisada.
- `FAMILY_REMOTE_ENABLED` distingue recursos familiares dos diagnósticos exclusivos de `FAMILY_STAGING`; credencial temporária, textos de teste e espelhamento laboratorial não aparecem na variante comercial. Redução de código e inspeção do DEX/manifesto no CI asseguram ausência de valores específicos do laboratório. Nenhuma chave, senha ou APK assinado entra no Git.
- O CI compila APK e AAB **não assinados**, com origem reservada `.invalid` e audiência fictícia. Não são distribuíveis. Próximos gates: propriedade/backup de chave, OAuth do pacote definitivo, configuração autorizada de API dedicada, testes físicos de login, bloqueio/liberação, compatibilidade de roteadores, privacidade/termos e compra única. A hospedagem de QA não é produção comercial. Nenhuma migração hospedada foi executada nesta etapa.

## ADR — descoberta independente de IP, 01/01/2027

O gateway IPv4 privado é descoberto da rota padrão da rede Wi-Fi atual pelo Android. Não existe detecção por lista de IPs de fábrica: 192.168.100.1, 10.0.0.1, endereços personalizados nas faixas privadas 10/8, 172.16/12 e 192.168/16 são reconhecidos. Duas rotas IPv4 distintas, endereços públicos ou sintaxe ambígua não são selecionados. O modelo e firmware são confirmados independentemente do IP, com adaptadores testados.

A camada de transporte é distinta: a política Android ainda permite HTTP local legado apenas nos dois endereços privados explícitos já revisados. O app consulta a política do sistema, prende a navegação e a sessão ao gateway único e não abre HTTP de origem não permitida. Não há uma lista de IPs dentro do leitor TP-Link ou da seleção Java; adicionar um transporte autorizado não exige trocar o parser. Para gateways novos, avaliar HTTPS com validação de certificado ou uma exceção local explicitamente revisada; jamais liberar HTTP global, ignorar certificados ou varrer a rede. A documentação Android (https://developer.android.com/privacy-and-security/security-config) confirma que exceções de HTTP são declarativas por domínio e recomenda evitar habilitação global.

A descoberta de um IP personalizado não certifica controle de acesso nesse roteador: apresentar o IP descoberto e modo Família quando ainda não houver transporte/adaptador confirmado. O ZTE legado mantém sua restrição de escrita existente até validar outros endereços; não mudar uma política física automaticamente.

Provas: teste Java com sete exemplos de IPs privados, rotas ambíguas, endereços públicos e mudança de sessão; 37 testes TP-Link (origens alternativas, nomes truncados, ACL off e proteção de transações). Android completo pendente da CI. O único TP-Link fisicamente confirmado para leitura permanece o TL-WR840N de Edson no IP 192.168.1.1.

### Presença Wi-Fi no TP-Link WR840N BR V6

A consulta explícita de aparelhos tenta ler as Estatísticas Wireless (`menu_wlstat`, `staTbl`) depois do inventário DHCP, usando somente a sessão local já autenticada. A associação positiva, com MAC único coincidente com a lista DHCP, pode ser exibida como `Wi-Fi · associado`. Se a tabela não estiver disponível, estiver incompleta ou ambígua, o aplicativo mantém `DHCP · presença não confirmada`; a ausência da tabela Wireless não significa que um aparelho cabeado esteja offline. MACs não são devolvidos à interface nem registrados nesta consulta. Este caminho é somente leitura e ainda depende de validação no firmware físico.

### Candidatos de transporte documentados — QA

A lista de exceções HTTP estritamente locais inclui agora 10.0.0.1 ([Intelbras RF1200](https://backend.intelbras.com/sites/default/files/2020-05/User-guide-ACtion-RF-1200-01.20.pdf)), 192.168.3.1 ([Huawei](https://consumer.huawei.com/br/support/content/pt-br15806301/)) e 192.168.15.1 ([Vivo](https://vivo.com.br/para-voce/por-que-vivo/vivo-explica/internet-e-conectividade/configuracoes-internet)), além dos dois endereços TP-Link existentes. Isso permite a tentativa de identificação **somente** no gateway real da rede autorizada, não varredura, login genérico, controle de outros modelos ou liberação global de HTTP. O Deco 192.168.68.1 é HTTPS e permanece fora da exceção. Um IP não reconhece fabricante; o ZTE em endereço alternativo exige o firmware exato antes de oferecer login nativo e qualquer escrita requer identidade autenticada. A experiência do endereço ZTE físico original é mantida. Firmware não reconhecido encaminha para a alternativa nativa Família. A leitura/criação ZTE em endereço alternativo foi exercitada somente em DOM sintético; teste físico continua obrigatório. A auditoria do APK confere todos os cinco endereços exatos, subdomínios desabilitados e proibição de HTTP no restante do app.


### QA: inventário TP-Link e reutilização do login salvo

A consulta Wireless pode encontrar uma estação associada sem concessão DHCP (por exemplo, IP estático); ela aparece como Desconhecido, sem inventar IP, fabricante ou identidade, nem oferecer escrita. MACs duplicados no DHCP continuam excluídos do vínculo; a correspondência utiliza o MAC internamente, sem exibi-lo. O placeholder Unknown é mostrado em português. O estado é reconstruído a cada amostra sem duplicar a lista. O login TP-Link salvo continua criptografado e associado ao Wi-Fi/gateway local; quando o adulto toca Entrar com campos vazios no formulário reconhecido, somente a credencial desse Wi-Fi pode ser reutilizada. O envio automático continua proibido para esse adaptador. Nenhum novo bloqueio físico é habilitado.
