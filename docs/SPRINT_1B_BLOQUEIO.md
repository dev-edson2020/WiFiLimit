# Sprint 1B — Controle local de Wi-Fi (alfa 0.3.0)

## Entrega de desenvolvimento
- Modo "Iniciar controle" apresenta aviso explícito e pede consentimento de VPN do Android. "Somente medir" não ativa bloqueio.
- A medição continua local. Ao atingir a cota, o serviço em primeiro plano estabelece uma VPN local sem upstream, apenas enquanto o Wi-Fi físico padrão estiver validado. IPv4 e IPv6 são roteados para uma interface sem leitor ou encaminhamento de pacotes. Nenhum site, mensagem, endereço de destino ou pacote é inspecionado, registrado ou enviado.
- O próprio WiFi Limit fica excluído da VPN para medir a rede padrão e detectar troca para dados móveis. Antes e imediatamente após estabelecer, confirma a mesma rede física; se não puder, encerra a VPN e desarma a proteção. Callbacks de perda/capacidade e reconciliação a cada segundo fecham o túnel quando necessário.
- Parar controle, revogar autorização, perder Wi-Fi, mudar rede, adicionar tempo, zerar o contador ou uma nova cota diária encerra o túnel. Não há reinício após boot, modo VPN sempre ativa ou bloqueio do sistema. Se ocorrer falha, a prioridade é liberar a conexão e reportar o estado.
- Bloqueio é do aparelho instalado, sem senha administrativa do roteador, em redes Wi-Fi de casa e externas. A interface de teste também pode interromper conexões com a rede local durante o bloqueio. Não é controle dos outros aparelhos.
- Sem PIN, pareamento ou proteção contra desinstalação nesta alfa. Não é possível garantir o comportamento do Android/Samsung sem testes físicos. Não instalar no dispositivo supervisionado antes da validação. A possibilidade de breve interrupção na troca de rede deve ser medida.

## Aceite no aparelho real (preferir rede de casa)
1. Atualizar por cima da alfa anterior; confirmar versão 0.3.0-alpha01-dev na tela.
2. Wi-Fi ligado e conexão normal; tocar em Teste 1 min, Iniciar controle, Autorizar e iniciar. Aceitar a solicitação de VPN do Android.
3. Verificar acesso a um site novo antes de esgotar a cota. Aguardar 1 minuto de tela ligada/desbloqueada. Deve mostrar "Wi-Fi bloqueado". Abrir uma página nova (sem cache) para provar o bloqueio real.
4. Tocar em Parar controle: VPN deve sumir, conexão voltar imediatamente e tempo consumido ficar preservado. Se falhar, Samsung: Configurações > Conexões > Mais configurações de conexão > VPN > WiFi Limit > Desconectar. Não ativar VPN sempre ativa.
5. Repetir e tocar em +15 min ou Zerar contador: VPN deve fechar e abrir o acesso. Verificar novo bloqueio após a próxima cota.
6. Com bloqueio aplicado, desligar Wi-Fi e testar a conexão por 4G/5G. Sem ícone de VPN e dados móveis funcionando. Ligar Wi-Fi novamente com cota esgotada: bloqueio reaplica apenas nesta rede.
7. Repetir testes com Wi-Fi de outra rede autorizada, reinício, revogação de VPN, encerramento do Android e notificação Parar controle. Bloqueio não se inicia sozinho após reboot.
8. Caso qualquer liberação ou dados móveis falhe, interromper teste e priorizar correção; não distribuir para filhos/clientes.

## Documentação oficial
- https://developer.android.com/develop/connectivity/vpn
- https://developer.android.com/reference/android/net/VpnService.Builder
- https://developer.android.com/reference/android/net/ConnectivityManager
- https://developer.android.com/develop/background-work/services/fgs/service-types

Antes da publicação, revisar política de VPN/controle parental da Google Play, consentimento e requisitos de foreground service, PIN do responsável, acessibilidade e segurança. A aprovação comercial ainda não ocorreu.

## Evidência técnica (29/12/2026)
- Código compilado `f491b4d1e3f0a60b867f9e76dd964c6f0bb75915`.
- `testDebugUnitTest`, `assembleDebug` e `lintDebug`: sucesso. 38 testes unitários, zero falhas/erros, 6 avisos de lint e zero erros. Os testes verificam regras puras, não o comportamento físico da VPN.
- APK `0.3.0-alpha01-dev`, code 4; assinatura v2 verificada com certificado debug original. SHA-256: `fd5d20c58cb53526593138151212af59804015f382a2567d02628507f1000751`.
- [Instalador direto conferido por hash e HTTP 200](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/f6859f0c8ba19889b8123474f780c1b1660f73f3/downloads/WiFiLimit-v0.3.0-alpha01-dev.apk).
- Validação de bloqueio, desbloqueio e dados móveis no Samsung pendente; Edson pretende testar em casa.
