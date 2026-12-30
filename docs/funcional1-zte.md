# Meu Wi-Fi e Família · Verificação do lote funcional 1

Família exige Android vinculado e política inicial com limite salvo. No detalhe, Agendamento usa a revisão atual e a hora local do aparelho. Sempre ativa pausa manual contínua. Por horário retira a pausa e aplica a janela nos dias de início. Desativado retira os dois bloqueios. O limite diário permanece. O servidor confirma o envio, a releitura verifica a política e o relatório do aparelho confirma a aplicação. Uma pausa manual posterior prevalece sobre o horário.

Meu Wi-Fi atua só na rede residencial. O único firmware comprovado é ZTE F670L V9.0.11P3N10. O adaptador zte_f670l.js valida a identidade da regra pelos seis campos sub_ChildId, nome e configuração. O interruptor habilita ou desabilita uma regra existente e exige releitura. Habilitar uma janela não garante bloqueio imediato. O estado da regra não prova conectividade do cliente.

## Inspeção doméstica sem gravação

1. Em rede própria e no painel oficial já autenticado, conferir modelo e firmware. Interromper se divergirem, se houver nova solicitação de login ou se navegar exigir aplicar algo. Não enviar acesso remoto.
2. Abrir a lista de clientes conectados. Registrar localmente apenas títulos de colunas, seletores de tabela/linha, indicador de presença, interface, paginação e como aparecem nome, MAC e IPv4 ausentes. Verificar se há diferença entre concessão DHCP e cliente online.
3. Comparar localmente um aparelho conhecido com a regra correspondente. Compartilhar apenas uma estrutura mínima reconstruída com dados fictícios consistentes entre tabelas. Remover nomes, IP, MAC, SSID, serial e quaisquer identificadores reais. Não compartilhar HTML integral, HAR, cookies, tokens, logs de rede ou imagens do login.
4. Se a interface permitir visualização sem efeito, observar o formulário vazio de adição e os controles de horário sem editar. Anotar campos obrigatórios, tipos, opções e valores públicos de dias, início/fim, formato de 24h, fuso, validação de virada do dia e distinção entre criação e edição. Sair sem salvar. Não usar Aplicar, adicionar, alternar, excluir ou enviar requisições.
5. Antes de implementar, exigir documentação do fabricante ou ambiente descartável autorizado que demonstre criação, gravação de horários, retorno, rejeição e releitura. A inspeção visual sozinha não comprova a escrita.

## Critérios da integração futura

Separar descoberta, seleção e criação sem instalar app no cliente. Exigir lista completa e atual, identidade estável única e correspondência inequívoca. Nunca usar nome ou IP como chave. Omitir IPv4 ausente. Impedir seleção em caso de duplicidade, identidade desconhecida, regra já existente ou consulta parcial. Revalidar antes da confirmação. Confirmar depois por nova leitura de uma única regra nova com mesmos parâmetros e demais regras intactas. Em timeout, consultar sem repetir a escrita. Manter a criação desativada até validar esses critérios em laboratório.

## Lote 1b · Estado após inspeção de leitura

No F670L V9.0.11P3N10, Meu Wi-Fi → Consultar aparelhos consulta localnet → localNetStatus → Wlan_ClientStatBar e LANDevsBar e retorna ao controle parental. A leitura de cada tabela exige três amostras iguais. Se uma seção estiver vazia, indistinguível de carregamento sem o sinal de conclusão, a lista fica indisponível. Uma associação exige o MAC dos seis campos da regra. Um MAC aleatório diferente pode pertencer ao mesmo aparelho. Não há atribuição por nome ou IP. A prévia local não abre o editor do firmware, não seleciona o rádio e não aplica nada. O interruptor das regras já cadastradas segue o fluxo anterior.

### Ensaio separado, somente após autorização explícita para criar e remover uma regra de laboratório

1. Usar roteador de bancada no mesmo firmware, rede isolada e um cliente descartável com MAC estável, diferente do administrador. Confirmar recuperação local, acesso por cabo e procedimento de exclusão antes de autorizar escrita. Registrar em privado um inventário inicial de regras e de clientes. Interromper em caso de divergência.
2. Abrir addInstBar_ParentCtrl. Identificar por diferença um único novo índice. Comparar a lista _LuQUID_AccessDeviceList com as duas tabelas por MAC. Exigir uma correspondência sem regra. Selecionar apenas esse rádio e verificar os seis sub_ChildId. Cancelar e conferir o inventário. Se houver alteração, parar.
3. Com autorização de escrita confirmada, criar pelo painel oficial uma única regra de teste desligada com nome único, modo Banir Acesso à Internet e janela curta. Aplicar uma vez. Reabrir a página e verificar identidade, estado, dias, horas e toda a lista anterior. Em timeout, reler sem reenviar. Nenhuma regra anterior pode ser editada.
4. Apenas na regra descartável e dentro do escopo autorizado, conferir ativação, desativação, Dia todo, início e fim exclusivos ou inclusivos e virada de dia pelo relógio do firmware. Observar acesso do cliente antes e depois e reler a cada operação. Não presumir equivalência entre 23:59 e 24:00.
5. Remover exclusivamente a regra descartável pela identidade confirmada. Reler, comparar inventário e verificar acesso restaurado. Se algo for ambíguo, parar e encaminhar ao responsável local. Compartilhar somente resultados e estruturas sanitizadas, sem capturas brutas.
