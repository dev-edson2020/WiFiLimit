# WiFi Limit

<img src="web/assets/wifilimit-logo.svg" alt="WiFi Limit — rede e família" width="96">

**Limite de internet via Wi-Fi, sem bloquear o celular inteiro.**

Aplicativo Android em desenvolvimento para controle do tempo de internet na família. Mede o uso ativo em redes Wi-Fi, inclusive fora de casa, e pode pausar as conexões do aparelho onde está instalado. Não exige senha de administração do roteador e não pretende limitar outros aparelhos sem instalação/autorização.

[![Verificação do WiFi Limit](https://github.com/dev-edson2020/WiFiLimit/actions/workflows/verify.yml/badge.svg)](https://github.com/dev-edson2020/WiFiLimit/actions/workflows/verify.yml)

## O que já foi implementado

- Cota diária acumulada, com tela ligada e desbloqueada, Wi-Fi padrão validado e controle em execução; dados móveis ficam fora da medição.
- Bloqueio local por VPN consentida pelo Android, liberação ao parar e prioridade de segurança quando a rede deixa de ser Wi-Fi.
- Tempo extra ajustável (5, 15, 30, 60 ou valor personalizado); retirar bônus conserva consumo e configurações.
- PIN do responsável: seis dígitos, sessão única da área responsável, verificador derivado e limite de tentativas.
- Pausa manual e agendamento semanal, inclusive intervalos que atravessam a meia-noite.
- Navegação nativa: Início, Limites, Rede e Ajustes; temas claro/escuro e histórico local de sete dias.
- Modo supervisionado local com cadeado rápido em qualquer aba e tela simples de tempo e retorno à área responsável por PIN (uma vez por sessão, bloqueio manual e após 30 s fora do app); aviso quando restam até cinco minutos.
- Modo familiar: contrato, API, banco e cliente preparados e testados localmente. **O pareamento remoto não está em produção**.

A validação de bloqueio e retorno da conexão foi relatada pelo desenvolvedor em uma alfa anterior em Samsung. A troca para dados móveis, os horários e as demais funções da versão atual ainda exigem testes físicos. Não use este APK em aparelhos de filhos/clientes antes de confirmar esses fluxos.

## Instalação de desenvolvimento

[Abrir instalador Android 0.7.0-alpha01](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/72b5bf651f1141a462599188e089fce05513e569/downloads/WiFiLimit-v0.7.0-alpha01-dev.apk)

O pacote de desenvolvimento usa o sufixo `.debug`. **Não é distribuição comercial ou publicação na Google Play.** Teste no próprio telefone primeiro. Não ative VPN sempre ativa; se necessário, desconecte WiFi Limit nas configurações de VPN do Android.

## Arquitetura

| Componente | Tecnologia e responsabilidade |
| --- | --- |
| Android | Kotlin, Jetpack Compose Material 3, Gradle 8.13, JDK 17, SDK 36 (min 26) |
| Domínio | Cota, calendário, decisões de bloqueio, PIN, histórico e contratos testáveis |
| Execução | Serviço transparente em primeiro plano, estado da rede e VPN local autorizada |
| Backend familiar | Node.js, contrato HTTP, PostgreSQL com RLS e isolamento de dados; teste local com PGlite |
| Painel web | Prévia responsiva estática publicada na Vercel, sem conexão real ao aplicativo |

## Testes e desenvolvimento

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Windows: `gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.

Backend local (Node.js 24; sem credenciais ou infraestrutura externa):

```bash
cd backend/family
npm ci --ignore-scripts --no-audit --no-fund
npm test
```

O GitHub Actions executa as verificações no código. Há **94 testes unitários Android e 30 testes do backend** aprovados, além de cenário instrumentado em emulador Android 35 que confirmou navegação, tema, limite, agendamento, PIN e modo supervisionado. Um segundo cenário no emulador comprovou VPN real bloqueando conexão de um UID independente e liberando ao retirar pausa e parar controle. Um terceiro cenário em emulador confirmou esgotamento real da cota de 1 minuto, liberação em rede celular validada, retorno do bloqueio no Wi-Fi e liberação por tempo extra. São 127 casos de teste aprovados no total, além da auditoria do manifesto. O manifesto empacotado foi verificado sem permissão INTERNET e sem componentes de teste. A execução física no Samsung é uma etapa independente. O APK distribuído para teste usa assinatura de desenvolvimento preservada; os builds de CI não distribuem APK ou chave privada.

## Privacidade e limites técnicos

A VPN local não inspeciona nem envia tráfego, e o histórico conserva somente o total de minutos por dia no aparelho. Não coleta sites, mensagens, redes, localização ou lista de aplicativos. Não é um gerenciador do dispositivo: Android permite revogar a VPN, limpar dados ou desinstalar. PIN não substitui autorização do sistema. A ativação e a notificação ficam visíveis.

O modo familiar remoto depende de backend dedicado, consentimento, autenticação real, testes de segurança e em dois aparelhos. Não há conta, projeto de banco ou serviço remoto ativo nesta alfa.

## Referências e próximos passos

- [Prévia visual responsiva](https://wifilimit-web.vercel.app/) — dados simulados, não controla dispositivos.
- [Requisitos](docs/REQUISITOS.md) e [roadmap](docs/BACKLOG.md).
- [Medição](docs/SPRINT_1A_MEDICAO.md), [bloqueio](docs/SPRINT_1B_BLOQUEIO.md), [PIN](docs/SPRINT_1C_PIN.md), [agendamento](docs/SPRINT_2_HORARIOS.md), [navegação e histórico](docs/SPRINT_3_NAVEGACAO_HISTORICO.md), [modo supervisionado](docs/SPRINT_4_MODO_SUPERVISIONADO.md).
- [Modo familiar — arquitetura](docs/MODO_FAMILIAR_ARQUITETURA.md) e [backend de teste](backend/family/README.md).
- [Telas e design system de referência](design/aprovado/) — refinamento visual final será feito após a validação funcional.
- [Checklist de preparação Google Play e viabilidade da compra única](docs/GOOGLE_PLAY_CHECKLIST.md).

**Desenvolvido por Edson Meira.**
