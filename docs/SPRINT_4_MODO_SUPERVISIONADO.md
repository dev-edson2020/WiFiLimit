# Sprint 4 — Modo supervisionado local (0.7.0-alpha01)

## Entrega
- Em Ajustes, depois de configurar PIN, é possível ativar o modo supervisionado **no próprio aparelho**. A ação e o retorno à área do responsável exigem confirmação do PIN. Não confundir com o modo familiar remoto (ainda não implantado).
- A tela supervisionada mostra o tempo de Wi-Fi restante, o status real do controle/bloqueio, o horário de descanso e um único acesso à área do responsável. Não exibe controles de alterar cota, pausa, tempo extra, debug nem PIN.
- O modo é salvo no aparelho e só é restaurado se o PIN ainda existe. Ativar visualização supervisionada não inicia, para, altera nem reautoriza a VPN. O monitor conserva as regras em execução. Emergência: o Android ainda permite revogar/desconectar VPN, limpar dados ou desinstalar. Nenhum controle escondido.
- O responsável recebe aviso no aplicativo e na notificação visível quando restam até cinco minutos. A notificação mostra minutos restantes durante uso ou pausa e não repete som. Bloqueio/horário/pausa tem prioridade sobre aviso de tempo. Não coleta conteúdo, redes, dados móveis nem localização.
- Navegação e demais controles da alfa anterior permanecem no modo responsável.

## Teste físico
1. Atualizar por cima da 0.4 / 0.5 / 0.6. Confirmar PIN e horários preservados. Em Ajustes, configurar PIN se ainda não houver e tocar Ativar modo supervisionado; confirmar com o PIN.
2. Conferir que a tela supervisionada mostra tempo/estado sem botões de alteração. Abrir Área do responsável: PIN incorreto deve permanecer nessa tela; PIN correto abre as abas de configuração.
3. Ativar controle com um minuto, modo supervisionado; confirmar que o contador continua, o aviso aparece e o bloqueio é mostrado somente após VPN aplicada.
4. Entrar na área responsável para parar com PIN e testar retorno de Wi-Fi e troca para dados móveis. Emergência: desconectar VPN nas configurações Android; não usar VPN sempre ativa.
5. Fechar e reabrir sem alterar data: modo supervisionado deve persistir; reinício de aparelho não inicia VPN sozinho.

## Validação técnica preliminar
Gradle testDebugUnitTest, assembleDebug e lintDebug aprovados: 94 testes unitários e zero falhas; lint sem erros (14 avisos e 1 sugestão). APK 0.7.0-alpha01-dev, versionCode 9, assinatura v2 do certificado debug anterior. SHA-256 `729578f014b93e22742cac926f19896f95e38f2ada4f6bab43c179b84c6a38fe`. O cenário instrumentado passou no Android 35: modo supervisionado, reabertura, PIN incorreto/correto, agendamento e navegação sem VPN. [Execução GitHub Actions](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52457092534). Pareamento remoto continua em desenvolvimento.

[APK consolidado verificado por HTTP 200 e SHA-256](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/72b5bf651f1141a462599188e089fce05513e569/downloads/WiFiLimit-v0.7.0-alpha01-dev.apk).
- Teste de VPN local em emulador passou com requisição de UID independente a um endpoint de teste: conexão normal, duas interrupções e retorno tanto ao retirar pausa quanto ao parar controle. [GitHub Actions](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52457456058). 1 caso, nenhum skip. A permissão INTERNET e o probe existem exclusivamente no APK de instrumentação; manifesto empacotado do APK do usuário conferido sem INTERNET, sem always-on e sem backup.

- Emulador Android 35: cenário adicional confirmou cota real de 1 minuto, bloqueio HTTP efetivo do UID independente; ao trocar para rede celular validada, conexão voltou e a cota continuou esgotada. Retorno a Wi-Fi reaplicou o bloqueio e o bônus de 15 minutos restaurou o acesso. 1 teste, 0 falhas, 0 erros, 0 skips. [GitHub Actions](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52458415702). Validação física no Samsung e Wi-Fi calling seguem pendentes.
