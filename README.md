# WiFi Limit

<img src="web/assets/wifilimit-logo.svg" alt="WiFi Limit — rede e família" width="96">

**Limite de internet via Wi-Fi, sem bloquear o celular inteiro.**

Aplicativo Android em desenvolvimento para controle do tempo de internet na família. Mede o uso ativo em redes Wi-Fi, inclusive fora de casa, e pode pausar as conexões do aparelho onde está instalado. O modo familiar não exige senha de administração do roteador. A segunda modalidade, controle do Wi-Fi doméstico por roteadores compatíveis sem instalação nos outros aparelhos, tem um primeiro adaptador ZTE, cujo funcionamento inicial foi relatado pelo testador na versão 0.9.5; medições físicas independentes ainda pendentes. Não é compatibilidade universal.

[![Verificação do WiFi Limit](https://github.com/dev-edson2020/WiFiLimit/actions/workflows/verify.yml/badge.svg)](https://github.com/dev-edson2020/WiFiLimit/actions/workflows/verify.yml)

## O que já foi implementado

- Cota diária acumulada, com tela ligada e desbloqueada, Wi-Fi padrão validado e controle em execução; dados móveis ficam fora da medição.
- Bloqueio local por VPN consentida pelo Android, liberação ao parar e prioridade de segurança quando a rede deixa de ser Wi-Fi.
- Tempo extra ajustável (5, 15, 30, 60 ou valor personalizado); retirar bônus conserva consumo e configurações.
- PIN do responsável: seis dígitos, sessão única da área responsável, verificador derivado e limite de tentativas.
- Pausa manual e agendamento semanal, inclusive intervalos que atravessam a meia-noite.
- Navegação nativa: Início, Limites, Rede e Ajustes; temas claro/escuro e histórico local de sete dias.
- Modo supervisionado local com tela simples de tempo e acesso por PIN; bloqueio manual em Ajustes e retorno protegido após 30 s fora do app apenas no modo supervisionado. No modo responsável, trocar de aplicativo não encerra a sessão. Aviso quando restam até cinco minutos.
- Modo familiar: API/banco local permite criar perfis e organizar vários aparelhos vinculados por filho; testes reais em banco local. **O pareamento remoto não está em produção**.

A validação de bloqueio e retorno da conexão foi relatada pelo desenvolvedor em uma alfa anterior em Samsung. A troca para dados móveis, os horários e as demais funções da versão atual ainda exigem testes físicos. Não use este APK em aparelhos de filhos/clientes antes de confirmar esses fluxos.

## Instalação de desenvolvimento

[Abrir instalador Android 0.9.3-alpha01](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/d51b4c0cd53e77c5a888a27ddf0aebf1969384a8/downloads/WiFiLimit-v0.9.3-alpha01-dev.apk)

O pacote de desenvolvimento usa o sufixo `.debug`. **Não é distribuição comercial ou publicação na Google Play.** Teste no próprio telefone primeiro. Não ative VPN sempre ativa; se necessário, desconecte WiFi Limit nas configurações de VPN do Android.

### Laboratório 0.9.5-alpha01 — modo Wi-Fi de casa

[Baixar APK de laboratório 0.9.5](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.5-Laboratorio.apk) — atualização do pacote separado `.staging`, versão 16, assinatura original. Detecta o gateway IPv4 privado e oferece o primeiro adaptador para ZTE F670L, firmware V9.0.11P3N10 no endereço 192.168.1.1. Login opcionalmente salvo no cofre Android, lista dinâmica das regras existentes, controles Pure Neon, Aplicar e releitura da regra para confirmar gravação. Gerenciar regras abre o painel original autenticado para criação/edição manual. O bloqueio depende da política e dos horários do roteador. O pai não precisa instalar o app nos aparelhos para esse modo doméstico. Outros roteadores não têm integração nativa ainda. **Validado em painel sintético WebView e emulador; teste no roteador físico ainda obrigatório.** Utilize somente sua rede de confiança; o roteador legado usa HTTP local. A permissão opcional de localização é solicitada ao salvar login para reconhecer o Wi-Fi, sem enviar localização ao servidor.

### Laboratório familiar 0.9.4-alpha01 (histórico)

[Baixar APK de laboratório 0.9.4](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.4-Laboratorio.apk) — pacote separado `.staging`, versão 15. Entrada com duas modalidades, painel familiar Pure Neon, cartões e toggles individuais, convite com validação e botão Colar, aro supervisionado. O modo roteador apenas identifica o gateway e abre o painel original voluntariamente; **o bloqueio nativo pelo roteador ainda não foi implementado**. Ambiente fechado, credenciais temporárias e perfis fictícios para adultos voluntários, não instalar em crianças ou clientes.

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

0.9.2-alpha01: controle com autorização única explicada, retorno em primeiro plano antes de iniciar serviço, falhas explicitadas e toggle desligado, PIN sem repetição ao alternar aplicativos no modo responsável e cabeçalho sem cadeado. 108 unitários Android, 33 testes de backend, duas provas de interface e duas provas de VPN/cota em emulador aprovadas. Lint sem erros, manifesto e assinatura verificados; confirmar no Samsung.

0.9.3-alpha01: atalhos com ícones/textos alinhados e dimensões iguais; seis toggles padronizados, componente único com papel semântico Switch. Cliente familiar Android, agrupamento e checkpoint local implementados para futura integração. 129 unitários Android, 33 backend e quatro cenários instrumentados aprovados. Lint sem erros, assinatura e manifesto conferidos. Controle familiar remoto validado posteriormente em ambiente de laboratório Neon, ainda não em produção.

## Privacidade e limites técnicos

A VPN local não inspeciona nem envia tráfego, e o histórico conserva somente o total de minutos por dia no aparelho. Não coleta sites, mensagens, redes, localização ou lista de aplicativos. Não é um gerenciador do dispositivo: Android permite revogar a VPN, limpar dados ou desinstalar. PIN não substitui autorização do sistema. A ativação e a notificação ficam visíveis.

O modo familiar remoto depende de backend dedicado, consentimento, autenticação real, testes de segurança e em dois aparelhos. Existe um ambiente de laboratório isolado e gratuito, com acesso temporário consentido, testado em um Samsung de adulto e em emulador. Não existe autenticação ou distribuição comercial; não usar dados reais de crianças.

## Referências e próximos passos

- [Prévia visual responsiva](https://wifilimit-web.vercel.app/) — dados simulados, não controla dispositivos.
- [Requisitos](docs/REQUISITOS.md) e [roadmap](docs/BACKLOG.md).
- [Medição](docs/SPRINT_1A_MEDICAO.md), [bloqueio](docs/SPRINT_1B_BLOQUEIO.md), [PIN](docs/SPRINT_1C_PIN.md), [agendamento](docs/SPRINT_2_HORARIOS.md), [navegação e histórico](docs/SPRINT_3_NAVEGACAO_HISTORICO.md), [modo supervisionado](docs/SPRINT_4_MODO_SUPERVISIONADO.md).
- [Família escalável e roadmap](docs/FAMILIA_ESCALAVEL.md), [arquitetura](docs/MODO_FAMILIAR_ARQUITETURA.md) e [backend de teste](backend/family/README.md).
- [Capturas reais Android 0.9.1](design/evidencias/WiFiLimit-091-capturas-reais.png).
- [Design System Pure Neon aprovado](design/aprovado/pure-neon/DESIGN_SYSTEM.md) — tema claro e escuro, implementado na 0.9.
- [Padronização de toggles e cards 0.9.3](docs/SPRINT_10_TOGGLES_E_CARDS.md), [cliente familiar Android](docs/SPRINT_9_CLIENTE_FAMILIAR.md).
- [Correções de confiabilidade 0.9.2](docs/SPRINT_8_CONFIABILIDADE.md).
- [Sessão do responsável e bônus](docs/SPRINT_5_SESSAO_E_TEMPO_EXTRA.md).
- [Checklist de preparação Google Play e viabilidade da compra única](docs/GOOGLE_PLAY_CHECKLIST.md).

**Desenvolvido por Edson Meira.**


### Laboratório 0.9.6-alpha01 — refinamento visual do roteador

[Baixar APK de laboratório 0.9.6](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.6-Laboratorio.apk) — atualização do laboratório (versionCode 17), assinatura original. Cards Pure Neon nos dois temas, ícones Wi-Fi, toggles centralizados sem legenda repetida, margens seguras e botão de gerenciamento compacto. Após a releitura confirmar a alteração, a tela informa “Bloqueio ativado” ou “Bloqueio desativado”; isso indica estado da regra, não prova de tráfego bloqueado naquele instante. O aplicativo local anterior permanece independente. Verificação e atualização Android 12 aprovadas.


### Laboratório 0.9.7-alpha01 — sessão e navegação

[Baixar APK de laboratório 0.9.7](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.7-Laboratorio.apk) — atualização do laboratório (versionCode 18), assinatura original. Voltar preserva a sessão autenticada na mesma conexão por até 30 min desde leitura confirmada; Sair encerra a sessão local e suspende a entrada automática. Entrar e lembrar senha permite autenticação automática após expiração, somente com credencial criptografada e identidade de Wi-Fi reconhecida. O roteador mantém sua própria política de expiração. Cards e ícones usam as cores Pure Neon conforme o estado confirmado, com margens e botões renovados. CI Android 15 e instalação exata Android 12 aprovadas. Reabertura no equipamento físico precisa de reteste.


### Laboratório 0.9.8-alpha01 — autenticação no tema Pure Neon

[Baixar APK de laboratório 0.9.8](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.8-Laboratorio.apk) — versionCode 19, assinatura original. Fundo do login, WebView e janela harmonizados nos temas escuro e claro, tratamento das faixas e wrappers legados, campos e ações refinados. Formulário e envio originais mantidos; alertas permanecem visíveis e o modo Formulário original está disponível. Testes DOM e WebView com fixture aprovados; confirmação visual no roteador real pendente.


### Laboratório 0.9.9-alpha01 — acesso familiar Pure Neon

[Baixar APK de laboratório 0.9.9](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.9.9-Laboratorio.apk) — versionCode 20, assinatura original. Botão Entrar com o mesmo componente de ação primária dos modos local e familiar: largura integral, gradiente azul, ícone e estado desabilitado legível. Card, credencial temporária protegida, consentimento e Voltar alinhados, com credencial transitória limpa ao sair. Consentimento continua obrigatório e autenticação não foi substituída. O teste visual e a instalação foram aprovados.


### Laboratório 0.10.0-alpha01 — login e navegação simplificados

[Baixar APK de laboratório 0.10.0](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.10.0-Laboratorio.apk) — versionCode 21, assinatura original. Retirados os botões Opções de login e Formulário original. O formulário do roteador continua funcional, com fallback automático se a estilização falhar. Sair e Voltar são ações discretas sem bordas, com ícones e área de toque de 48 dp. Entrar e lembrar senha segue o gradiente Pure Neon, sem mudar o fluxo de autenticação, e Esquecer login salvo aparece somente se há login persistido ou preenchimento previamente habilitado. Testes de regressão e atualização Android 12 aprovados; reteste visual no ZTE físico pendente.


### Laboratório 0.10.1-alpha01 — login nativo e espelhamento de teste

[Baixar APK de laboratório 0.10.1](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.10.1-Laboratorio.apk) — versionCode 22, certificado original. Tela nativa no Pure Neon com usuário, senha e um único botão Entrar, sem marca ZTE, idioma ou ações duplicadas. A opção de salvar é solicitada no momento de entrar; credenciais só são persistidas após confirmação real do painel e mediante consentimento. Formulários desconhecidos ou com verificações adicionais usam o painel original, sem contornar desafios. Voltar usa o sistema Android. Espelhar para testes é opção voluntária e temporária do Laboratório; libera a entrada e a tela de login vazia, mas protege credenciais/invites e o login durante edição. Capturas visuais do componente vazio, testes Android e atualização exata aprovados; teste no ZTE físico pendente.


### Laboratório 0.10.2-alpha01 — consistência visual e tela Meu Wi-Fi

[Baixar APK de laboratório 0.10.2](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.10.2-Laboratorio.apk) — versionCode 23, assinatura original. Ação primária Pure Neon com uma única superfície arredondada e gradiente uniforme, setas à direita nas ações de navegação, card de espelhamento alinhado à identidade dos demais cartões. Modo doméstico nomeado Meu Wi-Fi, sem modificar o login nativo aprovado na 0.10.1 nem alterar as regras de rede. [Design System aprovado](docs/DESIGN_SYSTEM.md) registra as cores, componentes e critérios de validação. Testes Android e atualização exata aprovados; aparência física da nova versão ainda precisa de validação.


### Laboratório 0.10.3-alpha01 — entrada, Meu Wi-Fi e espelhamento familiar

[Baixar APK de laboratório 0.10.3](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/main/downloads/WiFiLimit-v0.10.3-Laboratorio.apk) — versionCode 24. Título Controle seu Wi-Fi, hierarquia de títulos alinhada à tela nativa aprovada, rótulo Versão de teste. Meu Wi-Fi ganhou card no Pure Neon com ícone centralizado, ação Acessar roteador e opções secundárias sem contorno; aviso HTTP e verificação de compatibilidade preservados. Espelhamento de teste abrange telas familiares sem campos privados em uso, mantendo bloqueio antes de digitar credenciais/códigos e enquanto há convite emitido. O login ZTE aprovado permanece intacto. Testes e atualização Android 12 aprovados; validar no Samsung.
