# Sprint 1A — Medição local real (Android)

## Entrega
- Leitura do estado da rede padrão do Android, IP local e gateway IPv4 disponíveis, sem varredura, SSID/MAC, localização ou captura de tráfego.
- Contagem estimada de tempo ativo em Wi-Fi físico com Internet validada, tela ligada e desbloqueada. VPN externa, dados móveis, tela bloqueada e períodos não observados não contam.
- Iniciar e parar explicitamente o serviço, notificação visível com ação de parar, sem início oculto ou automático ao ligar o aparelho.
- Limite diário configurável de 1 a 1440 minutos, tempo extra, persistência local e renovação de data. Não há PIN ou bloqueio real nesta entrega.
- Abertura manual do painel do roteador no navegador apenas para gateway IPv4 privado identificado na rede Wi-Fi. Não tenta autenticar nem mudar regras.
- Modo de demonstração web separado; seu painel continua não conectado ao Android.

## Validação necessária no Samsung
1. Ajustar limite para 1 minuto, iniciar medição e permitir notificação.
2. Wi-Fi validado + tela desbloqueada: tempo decrementa aproximadamente a cada segundo.
3. Apagar/bloquear a tela por 15 segundos e conferir que não consumiu todo esse intervalo.
4. Trocar para 4G/5G: deve pausar sem consumir dados da cota; voltar ao Wi-Fi e retomar.
5. Parar pelo aplicativo e pela notificação; confirmar notificação removida e tempo preservado ao reabrir.
6. Esgotar a cota: esta versão deve informar limite atingido, mas não bloquear a internet.
7. Conferir IP e gateway mostrados enquanto conectado; abrir o painel apenas se o IP corresponder ao roteador autorizado.
8. Reiniciar o aparelho: valor salvo é recuperado; medição precisa ser iniciada novamente.
9. Faltas de observação ou encerramento pelo Android podem perder até alguns segundos desde o último checkpoint. Alterações de relógio ainda exigem proteção antes do lançamento.

## Gate
Somente ativar um adaptador de bloqueio após essa medição e o encerramento serem validados no aparelho real. A categoria foreground service specialUse exige declaração e avaliação na Google Play antes de publicação comercial. Android com restrições de bateria pode parar o serviço. Não prometer medição de pacotes, proteção contra desinstalação ou restrição invisível.

Referências oficiais: https://developer.android.com/develop/connectivity/network-ops/reading-network-state ; https://developer.android.com/develop/background-work/services/fgs/service-types .

## Resultado técnico — 29/12/2026
- Gradle 8.13 / JDK 17 / Android SDK 36: `testDebugUnitTest`, `assembleDebug` e `lintDebug` executados com sucesso.
- 26 testes unitários, 0 falhas, 0 erros e 0 ignorados. Lint: 0 erros, 6 avisos de dependências e sugestões KTX.
- APK de desenvolvimento `WiFiLimit-v0.2.0-alpha01-dev.apk`, versão 0.2.0-alpha01-dev, code 2, minSdk 26. Assinatura APK v2 verificada, mesmo certificado debug da alfa anterior.
- SHA-256: `7ef1f5b581cd926e5d07934252558b2764993879c6f068ce8706a9615fe4e1fc`.
- Código compilado: `26a7cdb81be593ba5bfdc36db35d09e1a9a47dcc`.
- Testes físicos no Samsung pendentes. Bloqueio e pareamento remoto não implementados.

## Alfa 0.2.0-alpha02 — Facilitar a validação
- Ferramentas disponíveis exclusivamente em builds debug: "Zerar contador" mantém a cota configurada e limpa o consumo e os extras; "Teste 1 min" configura 1 minuto e inicia uma cota limpa.
- Não inicia a medição automaticamente; mantém o estado do monitor conforme antes da ação e invalida a amostra anterior para não cobrar um intervalo anterior ao reset.
- A versão comercial não exibe nem executa esses atalhos. Futuras exceções de cota devem ser autenticadas pelo responsável.
- A versão do APK aparece na tela para evitar confusão com os outros aplicativos e alfas.

- Validação: build Android Gradle, 29 testes unitários (0 falhas), lint sem erros (6 avisos), assinatura APK v2 verificada com o mesmo certificado debug. APK versão 0.2.0-alpha02-dev (code 3). Teste físico pendente.
- SHA-256: `19bd727836d4dd8cf212adccd1aa3a3d0134c5fe8f33088365860fd818dc5bc6`.
- [APK de teste](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/3aacfa67aa8b86152ef26c833243f558edea98ee/downloads/WiFiLimit-v0.2.0-alpha02-dev.apk).
