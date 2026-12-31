# Recuperação local pelo responsável

Na variante de teste, reutiliza-se a janela de PIN já existente e o verificador
local PBKDF2 com limitação de tentativas. Ao autorizar o primeiro controle
neste aparelho, o adulto cria o PIN de recuperação local; não é enviado ao
servidor e não é solicitado nas ações rotineiras do painel. PIN de outro
aparelho não é compartilhado automaticamente. Recomenda-se concluir esta
configuração pelo adulto presente, antes de entregar o aparelho.

Ao pedir parada pelo próprio app supervisionado, é necessário verificar o PIN
local. O serviço recebe uma autorização de uso único, válida 15 segundos,
vinculada ao registro atual de PIN. O antigo booleano de parada não basta
mais na variante familiar. Autorizações não são salvas nem reutilizadas. O
app continua permitindo as funções de emergência e a revogação da VPN pelo
Android, assim como a liberação em caso de falha de comunicação de 24h.
Sessões antigas sem PIN podem ser paradas para evitar deixar alguém preso;
na próxima autorização, o adulto configura o PIN.

## Validação
- Testes de autorização ausente/incorreta, expirada, PIN trocado, replay e
  relógio monotônico retrocedido.
- Emulador: PIN errado, tentativa de parada com o antigo booleano, parada
  por autorização verificada, reinício do controle, replay recusado e
  revogação autorizada pelo responsável remoto.
- Ainda falta teste físico e validação visual da interação no aparelho
  supervisionado. Não constitui bloqueio do Android, proteção contra
  desinstalação nem sistema de administração do aparelho.
- Login Google real, recuperação comercial de PIN e exclusão de conta
  permanecem etapas distintas; nenhuma credencial real usada nesta rodada.
