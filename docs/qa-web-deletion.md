# QA — solicitação de exclusão fora do Android

O Google Play exige um caminho acessível externamente para solicitar a exclusão da conta quando o app permite criação de contas. Fonte oficial: https://support.google.com/googleplay/android-developer/answer/13327111 . Revalidar antes da publicação.

O contrato isolado em `backend/family/qa/web-deletion-contract.mjs` simula uma futura página de autosserviço, sem instalação do app e sem criar conta nova para quem não tem conta. Não está roteado em Vercel, empacotado para implantação ou aplicado ao Neon.

- Origem HTTPS exata, JSON limitado, limitador injetado, desafio aleatório de 5 minutos e prova distinta.
- Após confirmação explícita, apenas asserção Google criptograficamente validada, com nonce fresco e subject correspondente, autoriza exclusão. Nos testes, verificador sintético controlado; não usar essa fixture externamente.
- Transação reusa os limites da exclusão Android: somente a família daquele adulto, credenciais de outros responsáveis intactas, aparelho desvinculado pode receber a prova de liberação por até 24h. Não criar sessão durável ou conta para alguém ausente. Recibo temporário de confirmação/replay e desafio sem identidade Google associado.
- Sem token Google no armazenamento do navegador, sem anúncio, sem publicação, sem excluir nenhuma conta real. O contrato não promete recuperação de recibo expirado.
- Testes locais descartáveis: origem/limites/consentimento, exclusão e repetição idempotente de confirmação, liberação e isolamento de família, ausência de conta, desafio expirado e nonce comum recusados.

Próximos passos numa fase de distribuição: integrar verificador Google real, origem autorizada do cliente web, remoção periódica dos artefatos expirados, interface acessível em pt-BR, política/termos com responsável e canal de contato aprovados, revisão de segurança/privacidade, teste fechado físico e publicação do link apenas após autorização e funcionamento verificado. Não criar novos clientes OAuth, host ou cobrar neste contrato de QA.
