# Sprint 5 — Sessão do responsável e bônus de tempo (0.8.0-alpha01)

## Três entregas consolidadas
1. PIN uma vez ao acessar a área do responsável; limite, horários, pausa, parada e tempo extra sem nova autenticação. Ao criar/alterar o próprio PIN, continua a verificação de dois campos para evitar digitação acidental. A sessão é apenas em memória; bloqueio manual, reinício de processo ou 30 segundos fora do aplicativo exigem novo acesso.
2. Cadeado no cabeçalho em qualquer aba. Tocar nele ou voltar a partir da home bloqueia a área sem pedir PIN, preservando o controle e suas regras.
3. Tempo extra: 5, 15, 30, 60 minutos ou valor personalizado, além de opção de retirar o bônus de hoje mantendo o consumo. Limite total de 24h. Não substitui agendamento ou pausa manual.

## Evidência
- 95 unitários Android sem falhas, lint 0 erros e APK / instrumentação compilados.
- [Interface Android 35](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52489861919): 1 teste, 0 falhas, erros ou skips.
- [Cota e rede Android 35](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52489862047): 1 teste, 0 falhas, erros ou skips. A cota esgotou em 1 minuto, bloqueio HTTP foi comprovado, celular liberado, Wi-Fi bloqueado novamente e bônus restaurou acesso.
- [APK 0.8.0-alpha01-dev](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/0e778064a593d24386f526f220fd5566275f7b9e/downloads/WiFiLimit-v0.8.0-alpha01-dev.apk), versionCode 10, assinatura original, SHA-256 e356159318afd89b061a2b6e83ce02e48ffcd82e73881d2d71ee594afe60ad58, HTTP 200 e manifesto conferidos.
- Confirmar no Samsung: atualizar por cima da versão anterior, entrar com PIN apenas uma vez, mudar limite e bônus, tocar cadeado e reabrir, verificar VPN. Backend ainda local; não houve alteração de banco ou contratação.
