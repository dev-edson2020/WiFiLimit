# QA: renovação de sessão sem login repetido

Não foi habilitada a API de produção nem alterado o cofre/sessão usados
atualmente pelo aplicativo. Esta prova usa banco descartável e contrato
Kotlin sem chamada de execução. O objetivo é recuperar o caso em que
o servidor renovou um token, mas a resposta não chegou ao Android.

1. Antes de renovar (proposta: nos últimos sete dias de validade), gerar
   token candidato de 32 bytes aleatórios e salvar o par em diário cifrado
   e atômico. Não enviar se a gravação não for confirmada.
2. Servidor rotaciona a sessão válida para o digest do candidato e retém
   recibo de digests por cinco minutos. A mesma dupla recupera o mesmo
   resultado sem prolongar a validade. Token anterior nunca autentica
   requisições normais; outra dupla, sessão revogada ou rotacionada não
   é recuperável pelo recibo.
3. Se o recibo vencer, o cliente consulta somente o candidato que já havia
   persistido. Se ainda válido, recebe confirmação autenticada do papel e
   expiração; não recebe o token antigo ou um token gerado pelo servidor.
4. Somente após confirmação e gravação durável tornar candidato a sessão
   corrente. Erros de rede, 429 e 503 preservam o diário, sem logout ou
   repetição imediata. Se ambas as credenciais estiverem inválidas, solicitar
   novo acesso ao adulto. Não confirmar papel ou prazo divergentes.
5. CAS de versão impede que uma resposta atrasada sobrescreva outra conta
   ou sessão. A implementação de logout/conta trocada deve coordenar a
   revogação de ambas as credenciais de uma renovação pendente.

**Resultados locais:** 68 testes da API, incluindo quatro novos casos de
renovação segura; seis corridas PostgreSQL 19 com três pedidos concorrentes
(duas tentativas idênticas e uma concorrente) confirmaram um vencedor,
idempotência, rejeição de candidato revogado e família externa intacta.
Nove testes Kotlin preparados para validar gravação, perda de resposta,
expiração, concorrência de versão, papel e falhas; validar no CI Android.

**Antes de ligar no produto:** integrar ao cofre AES-GCM com diário atômico
e testes de migração/recuperação; conectar o contrato à API de teste real
somente após autorização; proteção contra abuso, limpeza agendada de
recibos vencidos, prazo e retry limitados; sincronizar logout e exclusão,
validar Google e dois dispositivos físicos. Não alterar a sessão que já
funciona enquanto essa integração não for verificada.
