# Sprint 2 — Pausa e agendamento local (0.5.0-alpha01)

## Funcionalidades
- Inclui os ícones de sol e lua da alfa anterior; alterações de tema não interferem na proteção.
- Pausar Wi-Fi agora: com o controle autorizado em execução, solicita bloqueio manual no aparelho. Retirar pausa libera somente a restrição manual; o horário e o limite diário continuam valendo. Parar controle libera todas as restrições. A pausa é da sessão e não inicia automaticamente após desligar ou reiniciar o aparelho.
- Agendamento semanal local configurável por dia de início, com horários de começo e fim. Exemplo: segunda 22:00 às 07:00 inclui terça de madrugada até 06:59. Início inclusivo, fim exclusivo. É possível desativá-lo; horário inválido ou intervalo idêntico não é salvo quando ativo.
- Limite diário, dias e horários são persistidos em armazenamento privado. O agendamento aplica o bloqueio somente quando o controle com VPN consentida está em execução, com rede Wi-Fi padrão validada. Não bloqueia redes móveis de forma intencional; transições ainda precisam de validação física.
- Prioridade de motivo: pausa manual, agendamento, limite diário. Remover uma restrição não elimina as demais.
- Enquanto a VPN de bloqueio está realmente aplicada, a contagem deixa de cobrar tempo. A amostra anterior é invalidada na abertura/fechamento, evitando cobrança retroativa; caso o bloqueio falhe, a prioridade foi manter conectividade, e o tempo permitido continua sendo medido.
- As alterações de pausa e horário passam pela mesma autenticação do PIN do responsável, se configurado. Não há novos dados coletados, servidor, login remoto, acesso administrativo ao roteador ou proteção contra desinstalação.

## Aceite no telefone
1. Instalar por cima da alfa 0.4.0, confirmar UI e botão sol/lua. PIN, cota e tema devem persistir.
2. Colocar limite superior a um minuto, iniciar controle com VPN. Pausar Wi-Fi agora com PIN; confirmar bloqueio em uma página nova. Aguardar 15 segundos e conferir que o contador não gastou esse intervalo. Retirar pausa com PIN; se não houver outra restrição, verificar liberação.
3. Entrar em Configurar horários. Escolher dia atual e intervalo que começa 1–2 minutos depois do horário atual e termina 1–2 minutos mais tarde; salvar com PIN. Testar bloqueio no início, liberação no fim e contador parado durante o bloqueio. Depois testar intervalo que cruza meia-noite.
4. Com horário restrito e pausa ativa, retirar a pausa: o bloqueio deve permanecer até o fim do horário. Com limite diário atingido, adicionar tempo não deve sobrepor horário restrito.
5. Parar controle e verificar liberação imediata; desligar Wi-Fi enquanto bloqueado e confirmar dados móveis; voltar ao Wi-Fi. Revogar VPN e verificar liberação. Se houver problema, desconectar VPN no Android. Não ativar VPN sempre ativa.
6. Fechar/reabrir e verificar persistência de horários e PIN. Reiniciar o aparelho: configuração continua salva; proteção só começa quando o responsável inicia o controle novamente.
7. Testar acesso a outro Wi-Fi: limite vai com o aparelho, não exige senha administrativa do roteador. Sem teste de desbloqueio e dados móveis não distribuir aos filhos/clientes.

## Limites
- Usa relógio local do Android; alteração de data/hora pelo usuário e restrições de bateria podem afetar a medição/agendamento. Não é serviço de supervisão remota nem dispositivo gerenciado.
- Android permite desconectar VPN e desinstalar. Segurança física, política de Google Play e experiência comercial ainda devem ser validadas.

## Resultado técnico — madrugada de 29/12/2026
- Implementação `d79663fe2ec0991bd84ece7607b71bc63263c63f`; cenários integrados `71bbd2c5fd010813543a36cddaec1adb35a1d856`. Todos os arquivos conferidos por hash com o GitHub.
- Gradle: testDebugUnitTest, assembleDebug e lintDebug executados com sucesso. 70 testes unitários (zero falhas, erros ou ignorados), incluindo comparação de horários em cada minuto de uma semana, interação pausa/agenda/cota, mudança para dados móveis e reset à meia-noite. Lint: zero erros, dez avisos e uma sugestão.
- Pacote Android `br.com.edson.wifilimit.debug`, 0.5.0-alpha01-dev (versionCode 7), minSdk 26. Certificado idêntico ao das versões anteriores; assinatura v2 verificada. APK SHA-256: `6092d26703f7dfde36fdaa74410802c3200eca6bfa7b535280a7056fe2bdb8d4`.
- [APK direto verificado (HTTP 200, hash coincidente)](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/d45e0e2b33b64e5e4ce9533545968db6521022c7/downloads/WiFiLimit-v0.5.0-alpha01-dev.apk).
- A alfa 0.4.0-alpha02 dos ícones foi compilada e testada, mas não distribuída separadamente, conforme solicitado por Edson. Tudo está incluído na 0.5.0-alpha01. A decisão física da VPN, a troca para dados móveis e a UI de agendamento ainda precisam do Samsung real. Edson confirmará após dormir.
