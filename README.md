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
- Modo familiar: API/banco local permite criar perfis e organizar vários aparelhos vinculados por filho; testes reais em banco local. **O pareamento remoto não está em produção**.

A validação de bloqueio e retorno da conexão foi relatada pelo desenvolvedor em uma alfa anterior em Samsung. A troca para dados móveis, os horários e as demais funções da versão atual ainda exigem testes físicos. Não use este APK em aparelhos de filhos/clientes antes de confirmar esses fluxos.

## Instalação de desenvolvimento

[Abrir instalador Android 0.9.1-alpha01](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/deab7ca5ee1278e89c89906b104a1151e100ffb7/downloads/WiFiLimit-v0.9.1-alpha01-dev.apk)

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

0.9.1-alpha01: navegação inicial corrigida, PIN em tela de acesso separada do modo supervisionado, Início de controle rápido sem contador, Limites com contador próprio. 108 unitários Android, lint sem erros, APK e instrumentação compilados; duas provas de UI e abertura fria e dois cenários de VPN/cota aprovados em emulador. Capturas nativas verificadas. Backend local evoluiu para múltiplos perfis: 33 testes aprovados, incluindo três filhos e quatro aparelhos. Sem implantação remota. Assinatura e manifesto conferidos; teste físico Samsung pendente.

## Privacidade e limites técnicos

A VPN local não inspeciona nem envia tráfego, e o histórico conserva somente o total de minutos por dia no aparelho. Não coleta sites, mensagens, redes, localização ou lista de aplicativos. Não é um gerenciador do dispositivo: Android permite revogar a VPN, limpar dados ou desinstalar. PIN não substitui autorização do sistema. A ativação e a notificação ficam visíveis.

O modo familiar remoto depende de backend dedicado, consentimento, autenticação real, testes de segurança e em dois aparelhos. Não há conta, projeto de banco ou serviço remoto ativo nesta alfa.

## Referências e próximos passos

- [Prévia visual responsiva](https://wifilimit-web.vercel.app/) — dados simulados, não controla dispositivos.
- [Requisitos](docs/REQUISITOS.md) e [roadmap](docs/BACKLOG.md).
- [Medição](docs/SPRINT_1A_MEDICAO.md), [bloqueio](docs/SPRINT_1B_BLOQUEIO.md), [PIN](docs/SPRINT_1C_PIN.md), [agendamento](docs/SPRINT_2_HORARIOS.md), [navegação e histórico](docs/SPRINT_3_NAVEGACAO_HISTORICO.md), [modo supervisionado](docs/SPRINT_4_MODO_SUPERVISIONADO.md).
- [Família escalável e roadmap](docs/FAMILIA_ESCALAVEL.md), [arquitetura](docs/MODO_FAMILIAR_ARQUITETURA.md) e [backend de teste](backend/family/README.md).
- [Capturas reais Android 0.9.1](design/evidencias/WiFiLimit-091-capturas-reais.png).
- [Design System Pure Neon aprovado](design/aprovado/pure-neon/DESIGN_SYSTEM.md) — tema claro e escuro, implementado na 0.9.
- [Sessão do responsável e bônus](docs/SPRINT_5_SESSAO_E_TEMPO_EXTRA.md).
- [Checklist de preparação Google Play e viabilidade da compra única](docs/GOOGLE_PLAY_CHECKLIST.md).

**Desenvolvido por Edson Meira.**
