# Proteção offline — 24 horas (decisão de 31/12)

Edson aprovou 24h desde a última confirmação autenticada da regra válida.
A regra vigente permanece durante falha temporária. No limite exato, o
serviço fecha o túnel de bloqueio, sem cancelar o vínculo, sem alterar
dados móveis ou redefinir consumo. Uma resposta autenticada com a regra
válida permite retomar o controle. Um vínculo ausente autenticado continua
a revogar imediatamente e encerrar o monitor.

A autorização é volátil e usa `SystemClock.elapsedRealtime`; alteração de
data/hora de calendário não prolonga o prazo. Erro de rede, HTTP 401/403/503,
regra inválida, revisão retrocedida ou conflito de checkpoint não renovam
a autorização. Só a política autenticada e aplicada ao vínculo atual pode
renová-la. Um reinício do processo exige nova regra autenticada, como no
laboratório atual, sem reutilizar autorização antiga.

## Evidência exigida
- JVM: fronteira 24h, renovação, ausência de prova, relógio monotônico
  retrocedido e ausência de renovação com falhas.
- Emulador Android: tráfego por UID independente bloqueado durante perda de
  API antes do prazo, liberado no instante de expiração acelerado por relógio
  injetado exclusivamente no teste; ao reconectar volta a bloquear, e ao
  revogar de verdade volta a liberar e encerra sessão. Sem esperar um dia.
- A interface mantém layout aprovado; apenas notificação de estado indica
  liberação temporária por falta de servidor.
- Teste físico ainda necessário, inclusive comportamento do Android ao
  encerrar/reiniciar aplicativo. Recuperação pelo responsável com PIN é
  requisito comercial; a autorização do adulto no aparelho supervisionado
  ainda deve ser validada separadamente. Esta mudança não implementa
  exclusão de conta, autenticação real ou controle persistente após reboot.

CI da branch QA, não produção; sem novo APK de distribuição.
