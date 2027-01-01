# Revisão de filtro WLAN fora do APK

O Samsung no código 42 mostrou o filtro desligado, Deny selecionado e zero entradas visíveis. Nesse cenário não há entrada para editar. O adaptador físico não cria entradas, não ativa o filtro e não troca a política global. A tela comercial continua oferecendo Família.

## Separação por capacidade

- selective.js compara a configuração completa antes e depois de uma única edição. A autorização e o vínculo de propriedade devem vir de um canal independente da página, nunca de uma descrição ou posição na lista.
- wr840n-br.js restringe a revisão ao TL-WR840N BR v6 Build 171225 Rel.78450n e verifica a estrutura do editor autenticado sem preencher campos. A permissão física é sempre falsa. Não há implementação de submissão.
- Um novo modelo precisa de seu próprio leitor, contrato de campos, lista de revisões comprovadas e autorização separada por capacidade. Manter WLAN, ACL de internet e Ethernet separados. Não reutilizar as opções do formulário ZTE ou da ACL de internet.
- Para conferir as regressões locais, executar node --test tests/router/wlan_selective.test.cjs na raiz. Os testes verificam apenas o contrato e o DOM sintético.

## Pré-requisitos para um teste físico futuro

1. Usar equipamento de laboratório em rede isolada e autorizada. Exigir canal administrador por cabo independente, recuperação física disponível, backup local válido e procedimento de restauração previamente ensaiado. Excluir a rede de trabalho.
2. Exigir filtro Deny já ativo e entrada de teste preexistente com propriedade verificável. Identificar separadamente controlador, alvo descartável autorizado e aparelho testemunha. Confirmar que o alvo está associado à WLAN e que o identificador não mudou. Nenhuma edição por índice ou nome.
3. Demonstrar inventário integral da interface correta, escopo único, identidade estável de cada entrada, estado de cada opção e comportamento do salvar oficial. A codificação foi identificada no firmware. Ainda faltam a confirmação do escopo e do vínculo do editor à entrada no equipamento, além da gravação, releitura e exclusão reversível. Um total coincidente não prova escopo.
4. Antes de qualquer autorização, vincular uma operação de uso único à sessão, rota, prazo, alvo e ação. Guardar o estado inicial no canal independente. Revalidar no instante da submissão. Qualquer mudança cancela a operação. Nunca enviar dados do painel para logs.
5. No ensaio autorizado, reler a configuração completa após a ação, inclusive se a resposta se perder. Não repetir o envio. Verificar tráfego do alvo apenas em Wi-Fi, sem fallback móvel, e continuidade do controlador e da testemunha. Releitura de regra não prova bloqueio.
6. A reversão compara novamente o estado integral e só inverte a entrada alterada. Confirmar configuração original, reconexão e tráfego. Se houver divergência, interrupção ou perda do recibo, interromper automação e usar o canal independente para recuperação supervisionada. Nunca sobrescrever mudanças concorrentes.

## Editor BR 171225 em memória

A análise do firmware fornecida pelo QA identifica wlAclAdv.htm pelo SHA-256 17999d7c3763f0da53577ed82e1967c8e18b13c7fb98804815c170087f0a4809. O laboratório wr840n-offline.js usa apenas uma cópia dos dados sintéticos. Exige filtro Deny já ativo, interface única de 2,4 GHz e identidade coincidente da interface da lista e do editor. A ausência de prova ou múltiplos SSIDs interrompem a revisão.

O ensaio registra ACT_ADD com opção 2 e Enabled igual a 0. Após a releitura, apenas o identificador recém-atribuído admite ACT_SET com opção 1 para ativar ou 2 para desativar. O teste de restauração remove somente a entrada desativada criada pela própria sessão e compara a lista integral. A remoção é exclusiva do laboratório. Nenhuma operação em massa ou ativação global integra o contrato. Para validar em equipamento, continuam obrigatórios rede isolada, administrador independente por cabo e os demais pré-requisitos acima. Outros modelos precisam de validação própria.
