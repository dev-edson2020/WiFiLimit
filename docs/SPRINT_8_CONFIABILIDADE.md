# 0.9.2 — Confiabilidade no acionamento e sessão

Relato no Samsung (0.9.1): cadeado no cabeçalho, controle de Wi-Fi sem efeito perceptível e PIN solicitado repetidamente. A causa exata no aparelho físico ainda exige validação; foram identificados problemas concretos no fluxo de autorização e na expiração da sessão anterior.

## Correções
- Cabeçalho sem cadeado. A ação de bloquear a área do responsável continua disponível em Ajustes.
- PIN uma vez ao abrir uma sessão nova. No modo responsável, alternar aplicativos ou permanecer mais de 30 segundos em segundo plano não encerra a sessão. Em modo supervisionado, o retorno à apresentação protegida continua possível e automático após a tolerância, exceto durante uma autorização de sistema já iniciada.
- Primeiro uso: explicação e consentimento explícito em português, com Cancelar em vez de um modo de medição que não bloqueava. Nas próximas ativações, o toggle inicia diretamente se as permissões permanecerem válidas.
- Estado de autorização visível desde o toque; toque repetido não cria múltiplos pedidos. Resultado de permissões processado quando a Activity está em RESUMED, evitando iniciar serviço de primeiro plano durante a transição de janelas do Android.
- Cancelamento ou falha retorna o controle a desligado e informa o motivo. Falha de aplicação da VPN encerra o controle, em vez de manter uma medição que parece protegida. Cota armazenada e limites preservados.
- Ativar controle inicia a contagem de tempo; Pausar Wi-Fi bloqueia imediatamente quando a rede Wi-Fi verificável está ativa. O bloqueio automático ocorre quando a cota termina ou há um horário restrito. Dados móveis continuam fora do controle.
- Nenhuma mudança na paleta, layout principal, modo claro/escuro ou backend familiar.

## Validação
Os testes de interface verificam sessão após mais de 30 segundos em segundo plano e cadeado removido; a prova local de VPN inclui PIN configurado, cancelamento e nova tentativa da autorização de VPN, bloqueio/liberação real de uma conexão de teste de UID independente e reinício sem repetir o aviso. O teste de cota cobre a transição para dados móveis. Não substituem o teste físico Samsung.
