# Sprint 3 — Telas Android e histórico local (0.6.0-alpha01)

## Entregas
- Navegação inferior real de quatro telas: Início, Limites, Rede e Ajustes. O início concentra contador, proteção e pausa, com atalho de acesso aos limites. Horários e histórico ficam em Limites; informações IP/gateway e o acesso manual ao roteador em Rede; PIN e privacidade em Ajustes. O seletor sol/lua está no cabeçalho de todas as telas. Botão Voltar retorna ao início.
- Histórico de uso diário local, com até sete dias incluindo hoje. Registros anteriores são arquivados na virada de dia da cota, com o tempo medido e orçamento daquele dia; dias sem medição não são apresentados como zero. Dados antigos descartados. Sem coleta de sites, apps, SSID, localização ou nomes.
- Limpar dias anteriores solicita confirmação e, se configurado, PIN. Preserva consumo, cota, tempo extra, regras e horário de hoje. Alterações de data/relógio seguem a política local de cota; nenhum reset artificial do relógio durante os testes.
- Mantém o código de VPN, PIN, cota e agendamento já aprovado tecnicamente. Nenhum login, pagamento ou pareamento remoto ativo; a tela Ajustes deixa isso explícito.
- Contrato de domínio para futuro pareamento familiar, com convite aleatório, expiração, aceite nos dois aparelhos, revogação e revisão monotônica de configuração. Os modelos são testes/estrutura para um servidor futuro, não simulam um vínculo funcional na UI.

## Teste de aceite
1. Atualizar por cima da alfa anterior. Confirmar os quatro destinos, sol/lua, PIN, cota e horários preservados. O toque Voltar de outra página retorna a Início.
2. Início: teste de um minuto, iniciar controle consentido, bloqueio, parar com PIN; pausa e retirada de pausa; verificar acesso por dados móveis após perder Wi-Fi.
3. Limites: editar cota e horário com PIN, inserir intervalo que começa poucos minutos à frente, verificar começo e fim. Conferir histórico de hoje e dias anteriores. Se ainda não houver registros, os dias não medidos precisam mostrar Sem registro.
4. Rede: conferir IP/gateway atual e acesso somente ao painel do roteador autorizado; não é necessário informar senha para o bloqueio local.
5. Ajustes: configurar/alterar PIN se desejar, confirmar que modo familiar está marcado em preparação. Limpeza de histórico de dias anteriores não altera cota de hoje.
6. Na próxima virada de dia com consumo medido, conferir que o dia anterior aparece no histórico; não mudar o relógio para acelerar. Restrição remota não está disponível nesta alfa.

## Validação técnica — 29/12/2026
- Build Android Gradle/JDK 17/SDK 36: 89 testes unitários aprovados, zero falhas e erros. Lint: 0 erros, 11 avisos e 1 sugestão. APK 0.6.0-alpha01-dev (versionCode 8), assinatura APK v2 com o mesmo certificado de desenvolvimento.
- SHA-256 do APK: `32496fdc3420987509c489101986cc173ef9acad6b7a17f5bdc4d639017671d0`. [Instalador direto conferido](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/3f1e0ee9eb3a8a4590bb7473fe579982af447ff8/downloads/WiFiLimit-v0.6.0-alpha01-dev.apk).
- O Android não inclui integração de rede; fundação do modo familiar testada localmente em separado (20 testes SQL/API adicionais). Validação da navegação, histórico, horários e transição Wi-Fi/dados móveis no Samsung ainda pendente. Não distribuir como versão comercial.

## Teste de interface instrumentado
O GitHub Actions executou `connectedDebugAndroidTest` no emulador Android 35 e aprovou o cenário nativo de navegação, sol/lua, limite de um minuto, configuração do PIN, tentativa de alteração com PIN incorreto, autorização correta e remoção do PIN. [Execução independente](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52455721609). O cenário não estabelece VPN; bloqueio físico/agendamento e dados móveis devem ser testados em aparelho real.
