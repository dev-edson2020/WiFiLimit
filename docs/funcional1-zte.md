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
