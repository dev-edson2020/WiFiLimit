# QA local — encerramento do controle familiar

## Evidência executada
`node --test commercial-auth.test.mjs`: 7 testes passaram, inclusive dois novos
casos de contrato HTTP com PostgreSQL embutido (PGlite), identidades fictícias,
tokens locais e verificador Google injetado. Nenhum banco, conta ou aparelho real.

- Responsável autorizado revoga vínculo com regra em estado bloqueado: criança
  ainda autentica e recebe HTTP 200 com lista vazia; outra família não pode
  revogar; regra antiga e novo relatório são rejeitados. Isso é evidência do
  contrato, não confirmação de que uma VPN Android foi fechada.
- Revogar primeiro a sessão da criança produz HTTP 401, mesmo depois de revogar
  o vínculo. O coordenador Android trata erros de autenticação como OFFLINE,
  preservando a política anterior. Logo, apagar sessão/dados antes de uma
  liberação autenticada pode manter uma restrição no aparelho.

## Contrato recomendado antes da implementação de exclusão
1. Autenticar de novo o responsável, confirmar o escopo e registrar pedido de
   exclusão idempotente. Impedir novos vínculos, políticas e convites imediatamente.
2. Revogar os vínculos e disponibilizar apenas um sinal autenticado de
   encerramento a cada aparelho associado. A sessão de liberação deve ter
   capacidade mínima, sem acesso aos dados da família e sem criar vínculos.
3. O aparelho interrompe o serviço, confirma fechamento do túnel, limpa o
   checkpoint e remove credenciais do controle remoto. Confirmar liberação
   somente quando efetivamente verificada, não ao receber o comando.
4. Apagar dados de acordo com o escopo solicitado e prazos aplicáveis; minimizar
   qualquer registro transitório de liberação. Uma exclusão não pode ficar
   indefinidamente condicionada ao aparelho estar online.
5. Tratar perda de rede, sessão expirada, resposta de erro, repetição e troca de
   responsável sem aceitar HTTP 401 genérico como ordem de desbloqueio.
   Regras remotas persistidas não devem reaparecer no modo local após desvincular;
   é preciso separar as configurações locais e remotas antes de liberar a
   exclusão comercial.

## Decisão pendente — duração offline
- Rede temporariamente indisponível: política vigente mantém-se conforme
  comportamento atual; não alterar nesta rodada.
- Proposta a validar com Edson: expiração finita e explícita da autorização
  remota, combinada com encerramento autenticado quando online; distinguir
  falha temporária de revogação real. Definir duração e procedimento de
  recuperação antes de modificar a aplicação. Evita tanto desbloqueio
  indevido por falha de rede quanto bloqueio indefinido após exclusão.
- Não se deve anunciar exclusão ou liberação confirmada até testar rede
  desligada/religada, fechamento real da VPN, reinício, falha de disco,
  revogação múltipla, troca de conta e limpeza de estado em dois Androids.

Somente testes de contrato e documentação nesta alteração. Nenhum endpoint de
exclusão criado; nenhum comportamento de monitoramento ou sessão alterado.
