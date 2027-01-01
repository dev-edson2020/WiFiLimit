# TP-Link TL-WR840N BR V6 — bloqueio seletivo

## Evidência física (01/01/2027)

O WiFi Limit 0.10.7-tplink-leitura-qa (código 31, CI 53147758118) autenticou pelo formulário nativo e exibiu dois clientes do DHCP com IP. Atualização das duas ações e retorno sem novo login passaram no Galaxy S10+. Nenhuma credencial, IP, MAC ou nome real é registrado no repositório. A leitura física não certifica bloqueio.

## Controle de acesso documentado no emulador BR oficial

[Emulador](https://emulator.tp-link.com/Emulator_TL-WR840NV6%28BR%29/index.htm), firmware 0.9.1 3.16 v0001.0 Build 171220 Rel.74012n; físico firmware distinto. [Manual](https://static.tp-link.com/2017/201712/20171222/1910012303_TL-WR840N_V6_UG.pdf). Emulador apenas lido: nenhuma regra salva.

- Menu `menu_fw`, regra `menu_fwrule`, host `menu_fwlan`. Página Regra: `enableFw`, rádio `act_en` para permitir não especificados, `act_dis` para negar, Salvar global `saveBtnClk` (jamais acionar automaticamente), tabela `fwtbl`; cabeçalho Descrição, Host LAN, Alvo, Horário, Regra, Status, Editar. Opções Adicionar Novo, Habilitar/Desabilitar Selecionado e Deletar Selecionado; nunca selecionar todos.
- Formulário de regra: `ruleName`, `internalHostRef` (selecionar host MAC exato, nunca Qualquer Host), `externalHostRef` (Qualquer Host), `scheduleRef` (Qualquer Horário), `action` (Negar), `enable` (inicialmente Desabilitado), `direction` (Interno/Externo — significado físico ainda precisa de validação de tráfego), `protocol` (Tudo, TCP, UDP, ICMP), `saveBtn`.
- Página host: tabela `lantbl`, Descrição/Info sobre Endereço/Editar, adicionar novo. Formulário: `mode` com opção `macMode`, `entryName`, `macAddr`, `saveBtn`. Modo MAC apenas, não IP/range; não alterar host alheio.

## Política antes de escrever

`tplink_acl_contract.js` é um planejador puro, ainda não conectado aos comandos do Android. Exige identidade exata do equipamento, sessão atual, controlador identificado, presença física da estação, ACL já habilitada e comportamento padrão permissivo; não muda configuração global. Cria somente regra desabilitada pertencente ao app, releitura antes de habilitar e releitura final; liberação de regra exclusiva permanece possível se o dispositivo sair do Wi-Fi. Recusa conflitos, duplicidades, curinga, modelo não provado e controlador. 11 testes sintéticos passaram localmente. Nenhum resultado de regra é tratado como medição de tráfego.

Próximos gates: identificar associação WLAN e host MAC real sem publicar os dados; mapear o firmware físico e sem escrita em equipamento ativo; desenvolver executor de transação protegido contra mudanças de rede e resposta perdida; provar bloqueio seletivo, outro dispositivo conectado e liberação com observação independente. Depois integrar toggles nativos e habilitar somente capacidades comprovadas. Não mudar automaticamente a ACL global nem regras existentes.
## Inspeção opcional e transporte de laboratório

Em Meu Wi-Fi, após a leitura DHCP, “Verificar controle de acesso” pede confirmação. Cancelar não inicia a consulta. Consultar repete a verificação de status e tenta abrir exclusivamente os menus documentados de controle, host e regra. A leitura pressupõe links internos, cabeçalhos e MAC único por host. Esses formatos ainda precisam de conferência física. O resultado resume as regras visíveis associadas por nome de host exato e MAC ao DHCP. Não comprova presença, cobertura de outras páginas, sentido do filtro ou tráfego. Nenhum MAC de host é devolvido à interface. Se a estrutura não coincidir, não usar dados parciais para controle.

O adaptador selectiveTransport recebe snapshot e dispatch apenas no laboratório. Requer host MAC já existente, prova independente de propriedade, sessão e rota fixadas, controlador conhecido para bloquear, associação atual e política permissiva. O driver precisa conferir a rota no instante do envio. Não existe dispatch físico, criação de host nem alteração global no aplicativo.

Reprodução com Node 22 — node --test tests/router/tplink*.test.cjs. A CI Android inicia pelo launcher e abre Meu Wi-Fi, depois injeta cartões sintéticos para testar cancelar e consultar. A travessia do DOM TP-Link é testada separadamente em Node.

Para Jarvis, primeiro conferir somente a leitura no BR V6, incluindo paginação, associação WLAN, controlador, identificação de host, limites de nome e valores de direção e protocolo. Não enviar identificadores reais. Com aprovação separada e em rede isolada, verificar criação desativada, inventário preservado, bloqueio de um cliente de teste, acesso simultâneo do controlador e de outro cliente, liberação e restauração. Interromper em caso de divergência, sem repetir gravação incerta.

## Reconsulta física e prova de cobertura

O QA do lote 2c35a21 no Samsung (código 37) informou três leituras até a etapa 86 com TP_READ_OK. Nas quatro tabelas, TP_PAGER_UNKNOWN e contagens de controles zeradas. A ACL estava desativada. Zero regras visíveis não comprova inventário vazio.

O diagnóstico passivo distingue rows (linhas observadas, sem cabeçalho), total (ARIA), declared (total anunciado), capacity (capacidade máxima), size (tamanho de página) e index/pageCount (indícios numéricos de paginação). Atributos data-* e legendas exatas são possibilidades de diagnóstico, sem alegação de que este firmware os forneça. A ausência de campo significa desconhecido. TP_META_ABSENT indica ausência de metadados adicionais. TP_META_HINT indica um indício. TP_META_PARTIAL e TP_META_CONFLICT invalidam a hipótese de página única. Nenhum código emite uma autorização de escrita.

Para dispensar paginação, exigir evidência independente por tabela no TL-WR840N v6 BR Build 171225 Rel.78450n. Documentação do fabricante ou contrato verificável do leitor deve estabelecer que a lista não tem truncamento, filtros, carregamento parcial ou cursor restante. Conferir totais independentes contra todas as linhas, antes de deduplicar, em duas consultas estáveis da mesma sessão. Em laboratório isolado, validar com inventários conhecidos vazio, unitário, no limite de página e acima dele quando suportado. Se houver páginas, exigir sequência completa, total reconciliado e ausência de duplicidade ou mudança entre leituras. Um limite máximo, uma tela sem botões ou a versão diferente do emulador não bastam.

Se não houver fonte independente, manter somente consulta e Família. Não produzir outro APK apenas para repetir a leitura. Registrar exclusivamente códigos fixos e contagens agregadas, sem conteúdo das linhas, documentos, scripts ou identificadores.

### QA físico do lote a93f9f5

Jarvis informou CI verde em da71f882 e teste no Samsung com Android 0.10.14, código 38. Primeira consulta às 17h15min38s interrompida na etapa 84 (TP_POLICY_WAIT), com três linhas DHCP, zero WLAN e sem observação das tabelas de hosts e regras. As consultas das 17h16min08s e 17h16min43s atingiram TP_READ_OK na etapa 86 com três linhas DHCP, três WLAN, zero hosts e zero regras visíveis. Nas quatro tabelas, TP_PAGER_UNKNOWN e TP_META_ABSENT, sem total, capacidade ou contagem de páginas. ACL desativada.

A primeira leitura ainda pode falhar. A cobertura do inventário permanece desconhecida. Manter consulta e alternativa Família. Nenhuma autorização de escrita ou nova compilação para repetir a mesma investigação. Retomar somente com evidência independente específica do firmware, conforme os critérios acima.

### Matriz de capacidades após o QA do código 42

| Equipamento | Evidência de leitura | Bloqueio pelo roteador | Horários e limite diário |
| --- | --- | --- | --- |
| ZTE F670L V9.0.11P3N10 | Login e inventário | Bloqueio e liberação manuais já validados no fluxo existente | Leitura de horário. Gravação e cota diária sem validação neste registro |
| TP-Link TL-WR840N BR v6 00000006, 0.9.1 3.16 v004c.0 Build 171225 Rel.78450n | Login salvo, DHCP, estações, estado do filtro Wi-Fi e regras visíveis | Indisponível. Simulação isolada em WebView | Usar Família nos aparelhos Android vinculados |
| TP-Link Archer C6 V4 | Menus em emulador, com Router e AP distintos | Pendente | Pendente |
| Huawei AX2S, HG8245Q2, Intelbras W5-1200F, Sagemcom F-ST 3486, ZTE ZXHN F6645 | Guias por modelo. Títulos sintéticos só impedem associações incompatíveis | Pendente | Pendente |
| EX1500 e demais revisões | Sem adaptador validado nesta versão | Indisponível | Usar Família |

Fontes locais incluem [triagem por fabricante](../tests/virtual/README.md), [referências brasileiras](../tests/virtual/brasil.md) e o registro RouterAdapters. Capacidades de uma revisão não se transferem a outro modelo. Família depende de vínculo autorizado e controla Wi-Fi no Android. Dados móveis ficam fora do limite.

Jarvis confirmou no Samsung, revisão 435890c, código 42, etapa 86 com TP_READ_OK. Dois leases, duas estações e total WLAN de dois. Filtro Wi-Fi desligado, modo Deny selecionado, apenas cabeçalho e zero linhas de dados. ACL de internet desligada, hosts e regras com zero linhas visíveis em tabelas filtradas. Nenhuma comprovação de bloqueio físico.

O lote local 2261464 acrescenta a comparação passiva da lista MAC carregada e do nome de rede, ainda sem validação física. Um total coincidente não comprova cobertura de todos os SSIDs. A única transação executável de filtro WLAN usa a página de teste sem acesso à rede. Não gerar nova compilação apenas para repetir a coleta. Qualquer futura escrita exige ambiente isolado autorizado, inventário integral por SSID, controle independente, alvo autorizado, preservação das demais entradas, releitura, reversão e confirmação de tráfego.
