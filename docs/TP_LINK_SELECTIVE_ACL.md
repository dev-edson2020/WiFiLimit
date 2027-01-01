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
