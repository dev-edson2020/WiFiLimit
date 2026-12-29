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
