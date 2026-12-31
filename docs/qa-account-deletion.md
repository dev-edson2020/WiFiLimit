# QA: exclusão de conta familiar sem prender o Wi-Fi

**Somente prova em banco descartável.** Não existe endpoint de exclusão real
habilitado nem migração em provisionamento. Nenhuma conta real foi removida.

- Abrir desafio de exclusão separado de login, vinculado à sessão adulta
  autenticada, válido cinco minutos e substituído ao gerar novo desafio.
  Na integração comercial, verificar novamente Google, a finalidade, o nonce,
  o sujeito e a atualidade da autenticação; pedir confirmação clara.
- Em transação, remover dados da família alvo (cadastro, perfis, convites,
  vínculo, regra, consumo e bônus), invalidar todas as sessões adultas.
  Não remover um aparelho referenciado por outra família.
- Para aparelhos órfãos, invalidar a sessão inteira, mantendo apenas seu
  digest opaco temporário, com prazo máximo de 24h (ou a expiração original
  se anterior), sem vínculo, nomes, identificador de conta ou histórico.
  O adaptador de teste só responde GET /v1/links com lista vazia. Não permite
  renovar token, consultar perfis, registrar, parear ou enviar relatórios.
  O Android já libera ao receber lista vazia autenticada e, se não houver
  comunicação, libera após a validade offline de 24h testada anteriormente.
- A rotina de expiração elimina os digests vencidos; produção precisará de
  tarefa de limpeza garantida e política de retenção/privacidade aprovada.
  O login após exclusão explícita cria uma conta nova, vazia, com novo ID.

## Evidência
10 testes de autenticação/exclusão em PGlite, incluindo nonce de login
inadequado, nonce vencido, substituição, conta ou sessão incorreta, replay,
remoção de dados/contas/perfis/bônus, escopo restrito, renovação recusada,
expiração e outro grupo familiar preservado. Seis rodadas nativas em
PostgreSQL 19 descartável, quatro conexões simultâneas (duas exclusões,
rotação de sessão e atualização de regra): uma exclusão efetiva, nenhum
vínculo/regra residual e outra família intacta.

O SQL de prova usa bloqueio conservador de tabelas para serializar escritas.
Antes de liberar endpoint, revisar bloqueios/concorrência/capacidade,
tempo-limite e repetição de transações, rotinas de expiração, autenticação
Google real, fluxo de confirmação, política de retenção, auditoria
minimizada e teste físico de dois aparelhos. Não representa conformidade
legal automática. Nada foi implantado no serviço remoto.
