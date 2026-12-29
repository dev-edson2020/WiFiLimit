# Plano de testes e critérios de aceite

## Unitários (domínio)
Cota começa com 120 minutos; conta apenas Wi-Fi + tela ativa/desbloqueada + proteção ativa; não conta 4G/5G, desconexão, rede desconhecida, tela apagada, tela bloqueada ou lapsos de processo. Mudança de SSID não reinicia cota. Transição de dia zera bônus e consumo. Data regressiva não concede cota. Tempo extra e alteração de limite preservam consumo. Bloqueio decidido quando a cota está esgotada, pausa manual ou horário restrito, sempre com Wi-Fi validado e proteção ativa.

## Integração em celular físico (gate obrigatório)
1. Configurar 1 min. Tela ligada no Wi-Fi: contador avança. Bloquear tela 30 s: não avança.
2. Retomar até atingir limite: navegador e aplicativos não navegam pelo Wi-Fi; verificar estado do app.
3. Desativar com PIN: ícone VPN some e conexão volta sem reiniciar. Repetir várias vezes, inclusive após erro.
4. Esgotar novamente: desligar Wi-Fi; dados móveis continuam livres. Voltar ao Wi-Fi deve manter cota.
5. Conectar outra rede Wi-Fi: não zerar cota. Reiniciar processo/aparelho: preservar cota e indicar autorização ausente.
6. Testar limite, pausa manual, tempo extra e mudança de data. Simular rede instável e revogação pelo Android.
7. Testar acessibilidade, toque 48dp, contraste e textos em ambos os temas. Confirmar que chamadas móveis de emergência não dependem do fluxo de bloqueio; Wi-Fi calling precisa de validação.
8. Confirmar que desinstalar ou sair não deixa VPN presa. Nenhuma coleta de tráfego ou credenciais em logs.

## Evidência
Registrar versão, modelo Android, horário e resultado por caso. Teste lógico nunca substitui execução física. A prévia visual da Sprint 0 não controla rede.

## Evidências atuais — madrugada de 29/12/2026
- Android 0.7.0-alpha01: 94 testes unitários aprovados; Gradle assembleDebug e lintDebug sem erros. Assinatura preservada e SHA-256 conferido.
- Backend familiar: 30 testes SQL/RLS/HTTP/loopback locais aprovados, sem serviço externo implantado.
- Emulador Android 35: cenário instrumentado aprovado para navegação, tema, limite, agendamento válido/inválido, PIN incorreto/correto, modo supervisionado e reabertura. [Run](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52457092534). Sem VPN neste cenário.
- CI de Android/backend: jobs de [validação](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52456522572) aprovados.
- Testes em Samsung da versão consolidada, inclusive transição física de rede e Wi-Fi calling, permanecem gate.

### Auditoria automatizada do manifesto
O script `scripts/verify_debug_manifest.py` confere o APK empacotado (não apenas o XML-fonte): identificador de debug, permissões mínimas, ausência de INTERNET, backup desabilitado, proteção BIND_VPN_SERVICE e opt-out VPN sempre ativa, ausência do helper de testes. Executado e aprovado no APK consolidado 0.7.0 e integrado à CI. Futuro modo remoto deverá revisar explicitamente o contrato antes de incluir permissão INTERNET.

### Prova real da VPN em emulador (29/12/2026)
[GitHub Actions — conexão de teste isolada](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52457456058) passou: um emulador Android 35 com Wi-Fi físico validado e um servidor HTTP somente no loopback do host. APK de instrumentação independente, com UID distinto e permissão INTERNET **somente no APK de teste**, fez uma requisição antes da pausa, falhou com VPN aplicada, voltou ao retirar a pausa, falhou ao reaplicar e voltou ao parar o controle. Relatório 1 teste, 0 falhas, 0 erros, 0 skips. Nenhum Wi-Fi de terceiros foi usado e o APK do usuário não tem essa Activity ou permissão INTERNET. Este teste melhora evidência do ciclo real da VPN, mas não substitui a validação em Samsung.

### Cota e transição Wi-Fi/dados móveis em emulador
Emulador Android 35: cenário adicional confirmou cota real de 1 minuto, bloqueio HTTP efetivo do UID independente; ao trocar para rede celular validada, conexão voltou e a cota continuou esgotada. Retorno a Wi-Fi reaplicou o bloqueio e o bônus de 15 minutos restaurou o acesso. 1 teste, 0 falhas, 0 erros, 0 skips. [GitHub Actions](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52458415702). Validação física no Samsung e Wi-Fi calling seguem pendentes.

### Regressão de sessão do responsável (0.8.0)
- PIN existente deve solicitar acesso uma única vez; limite, agendamento e retorno ao modo supervisionado não pedem nova senha. A sessão é volátil (reinício de processo), expira após 30 segundos fora do aplicativo e termina ao bloquear manualmente. Testar PIN inválido/cancelado, duas alterações sucessivas e retorno após expiração.
- Cadeado em qualquer aba deve bloquear a área responsável sem senha, sem alterar a VPN e sem expor os controles.
- Adicionar bônus personalizado, retirar o bônus sem zerar a cota, e verificar que a restrição é reaplicada quando o limite já foi consumido.

**Resultado 0.8:** 95 testes unitários aprovados; APK, teste instrumentado e lint compilados (0 erros, 14 avisos e 1 hint). [Interface e sessão](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52489861919) e [VPN/cota/transição de rede](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52489862047) passaram, cada um com 1 teste e nenhum erro, falha ou skip. Manifesto e assinatura original conferidos. Validação física da versão 0.8 pendente.

### Regressão Pure Neon (0.9)
- Verificar quatro abas em tela 360x800 dp do emulador, alternância claro/escuro, controles principais visíveis sem rolagem em tamanho padrão, toggles acionados por estado confirmado, agenda, PIN de sessão e bônus.
- Histórico, IP/gateway, ajuda/privacidade e ferramentas debug abrem sob demanda; modo supervisionado não exibe controles privilegiados. Manter testes de VPN independente e cota/transição de rede.

**Resultado 0.9.0:** 95 unitários, lint 0 erros, 14 avisos e 1 hint. APK e teste Android compilados; assinatura original e manifesto mínimo verificados. [UI](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52498021191) 1/1 sem falhas, erros ou skips (a etapa posterior de exportação de PNG falhou). [VPN loopback](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52496973561) e [cota/rede](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52496973532) 1/1 cada, sem erros/falhas/skips. Regressão de pausa corrigida e reteste passou; retry de cota após dependências HTTP 429 passou. Conferência física Samsung e inspeção visual de capturas nativas pendentes.

### Regressão da entrada (0.9.1)
- Abertura nova/reentrada: aba Início, sem contador circular na home; Limites apenas por navegação explícita. Recriação em configuração conserva a aba; retorno de fora reinicia Início e fecha diálogos passageiros.
- PIN configurado em modo responsável: entrada protegida com marca, não tela da criança. PIN correto abre Início; quick lock volta ao acesso do responsável. Modo supervisionado explícito e persistente mantém tela da criança quando reaberto; nunca expõe abas ou toggles privilegiados. Após PIN, Início.
- Abrir novamente com PIN persistido em novo Activity/ViewModel, testar dois estados de modo e expiração de sessão. Repetir os testes de VPN e cota; captura real da UI com instalação de APK de teste mantida até exportação.

**Resultado 0.9.1:** 108 unitários Android sem falhas e lint 0 erros, 19 avisos e 1 hint. [UI e abertura fria](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52504328497) dois testes completos (OK 1 cada, isolamento entre cenários) e 8 capturas PNG reais. [VPN](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52502697216) e [cota/rede](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52502696932) 1 teste sem falha/erro/skip cada na mesma implementação de controle, antes do ajuste final exclusivo do callback Voltar. Backend: 33 testes locais aprovados, 3 filhos/4 aparelhos com isolamento; nenhum banco implantado. Teste físico Samsung segue obrigatório.

### Regressão de autorização, ativação e sessão (0.9.2)
- [Interface e abertura](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52535770617): dois casos completos, incluindo PIN configurado, ausência de cadeado no cabeçalho, retorno após 31 s sem novo PIN, bloqueio explícito em Ajustes e persistência do modo supervisionado; oito PNGs reais.
- [Cota e transição de rede](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52535770303): um caso real de cota de um minuto, tráfego independente interrompido no Wi-Fi, liberado em rede celular, bloqueado ao retornar à rede Wi-Fi e liberado por bônus.
- [VPN e autorização](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52536597535): um caso com PIN configurado, cancelamento com o botão do diálogo do Android, nova autorização, pausa/liberação real, parada e reativação direta. A primeira execução tentou cancelar por Voltar e não encerrou o diálogo; o reteste corrigiu apenas o teste para tocar o botão Cancelar real. Código de produção idêntico nas provas.
- 108 testes unitários Android (0 falhas, erros ou skips), 33 backend local; lint 0 erros, 19 avisos e 1 hint. APK assinado com certificado original; manifesto mínimo aprovado. SHA-256: `3c5befa695b46b0547e08b0d2251d7ba8184a02e63ba79433076664ae38e19a7`. HTTP 200, 10.369.074 bytes conferidos.
- Teste físico no Samsung ainda necessário: não afirmar que a falha específica foi resolvida no aparelho antes de confirmar com Edson.

### 0.9.3 — Design System e cliente familiar Android
- [Cards nos dois temas](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52549430841): ícones, títulos e subtítulos compartilham o eixo central; dimensões e alinhamento vertical dos elementos verificados.
- [Cliente familiar](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52550333672): 21 testes novos de transporte/contratos, múltiplos perfis, confirmação e checkpoint; 33 backend local; sem serviço remoto.
- [Interface e abertura](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52551418127): dois testes completos, dimensões dos seis toggles (incluindo estados ligado, desligado e indisponível), navegação, PIN, igualdade de cards nos dois temas; oito capturas reais.
- [VPN local](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52551418148) e [cota e transição de rede](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52551418233): um cenário completo em cada, sem falha, erro ou skip. Acionamento do novo toggle validado contra tráfego HTTP de UID independente, consentimento, pausa, liberação, cota e dados móveis.
- Build local: 129 Android unitários sem falhas/erros/skips, 33 backend local aprovados; lint 0 erros, 22 avisos, 1 hint; APK e APK de teste compilados, manifesto mínimo e certificado original verificados.
- APK 10.418.285 bytes, SHA-256 `587e7ac9d9adb4893f129c35b65f1e5b42e6ca26f68192e91d41ef0d5edbaa7b`, download HTTP 200 e hash conferidos. Teste físico Samsung continua pendente.


### 0.9.3 — Validação física do laboratório familiar (29/12/2026)
- O mesmo APK publicado foi verificado com `apksigner` (assinatura v2 e certificado original), `zipalign`, SHA-256 e instalação lado a lado com a variante local em [Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52580306459). No Samsung físico, a instalação foi confirmada pelo testador após remover um aplicativo intermediário de arquivos e baixar novamente.
- Um adulto aceitou a credencial temporária e o convite no aparelho, e autorizou explicitamente o controle local e um teste breve de pausa remota. O servidor confirmou o vínculo e três revisões sucessivas: regra de 120 minutos sem pausa (`counting`), pausa (`blocked`) e retirada da pausa (`counting`). O reconhecimento da retirada chegou cerca de 31 segundos depois do relatório de bloqueio. O comando de liberação foi enviado automaticamente, sem depender da resposta do testador. O testador respondeu positivamente; orientado a encerrar o controle no próprio aparelho.
- Limitações: a evidência física é a confirmação de estado emitida pelo aparelho e recebida pelo servidor; não há captura independente de tráfego físico no Samsung, nem teste com dois celulares reais, iOS ou perfis infantis reais. A prova de tráfego independente permanece a instrumentação isolada no emulador. O intervalo de sincronização e a usabilidade do pareamento devem melhorar antes da comercialização. As credenciais temporárias, os identificadores dos vínculos e os prints de telas de teste não são publicados.


### 0.9.4-alpha01 — interface familiar Pure Neon
- [Verificação Android e backend](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52587975940): 145 unitários Android e 45 backend, 0 falhas/erros/skips, lint 0 erros (26 avisos debug; 27 staging), manifesto e isolamento aprovados.
- [Emulador Android 35](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52587975807): 2 testes sem falha/erro/skip: seleção dos modos, indicação honesta de integração de roteador em preparação, ida e volta da entrada familiar e mudança de tema; segunda prova de API/pareamento, bloqueio, tráfego UID independente, confirmação, liberação e revogação.
- [Pacote 0.9.4](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52588902389): 145 unitários e lint/manifesto aprovados. Reassinado com a chave original de laboratório, certificado SHA-256 conferido, zipalign e integridade ZIP aprovados; conteúdo do APK idêntico ao pacote testado, excluída assinatura. Versão 15, min API 26. Arquivo `downloads/WiFiLimit-v0.9.4-Laboratorio.apk`, 9.747.592 bytes, SHA-256 `611fb1ab9e430f0cea89f45cca0b2b00d18a7a2a0523d1e92a225a5abc54d771`.
- Limite: gateway e abertura do painel original apenas; nenhum bloqueio nativo no roteador. Login comercial, teste de dois Android físicos, consumo e permissões de produção permanecem gates.

- [Atualização real no emulador Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52589942770): APK local 0.9.3 e laboratório 0.9.3 instalados, o mesmo APK público 0.9.4 foi instalado por cima com `adb install -r`, versão 15 verificada e Activity aberta. A variante local permaneceu instalada. Não substitui validação física no Samsung.


### 0.9.5-alpha01 — primeiro adaptador de roteador
- [Verificação Android e backend](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52596193210): 145 unitários Android e 45 backend aprovados; 33 testes DOM sintéticos e testes Java Session/RouterScope aprovados. Lint com 0 erros (26 avisos debug, 38 staging); guarda de manifesto confirma aplicativo do roteador interno e exceção HTTP limitada ao endereço privado. As demais conexões permanecem HTTPS.
- [Provas instrumentadas Android 35](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52596193163): 5 testes, 0 falhas/erros/skips: seleção dos modos e ação indisponível em outro gateway, autenticação via WebView de origem sintética e escrita/releitura seletiva das regras, cofre Android Keystore e AAD, Activity do roteador sem gateway suportado, e VPN familiar com API/UID independente, liberação e revogação. Duas iterações prévias de fixture falharam por interpretação do estado do nó Compose e representação JSON da origem; corrigidas no teste, sem relaxar a segurança de produção.
- APK `downloads/WiFiLimit-v0.9.5-Laboratorio.apk`, pacote staging versionCode 16, SHA-256 `a02733fe34471ab8fb0fb39d52e00127bb04d705ee1625d557326f35e5882754`, 9.805.148 bytes. Reassinado com mesma chave original, alinhamento e integridade ZIP verificados; payload idêntico ao artefato validado, excluída assinatura. Nenhuma senha real ou fixture de teste incluída no APK.
- A compatibilidade inicial se restringe ao ZTE F670L firmware V9.0.11P3N10 no IP 192.168.1.1. O modo funciona sobre regras existentes; criação/edição manual no painel original. Outros roteadores não possuem adaptador, não afirmar controle universal. Teste físico de login, persistência, blackout real e liberação ainda é gate de comercialização.

- [Atualização real no Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52597974768): APKs local 0.9.3 e laboratório 0.9.4 instalados, atualização `adb install -r` para o APK público 0.9.5 original, versionCode 16 confirmado, abertura e coexistência verificadas. O roteador físico continua pendente de validação.

### 0.9.6 — refinamento do roteador
- Feedback físico 29/12: testador informou que o controle funcionou e mostrou a lista de regras na versão 0.9.5. Não equivale a uma medição independente de tráfego, nem valida todos os firmwares.
- Critério: cards com superfície Pure Neon clara/escura, ícone Wi-Fi vetorial, toggle centralizado sem legenda repetida e descrição acessível; margens de segurança, cabeçalho e ações compactos.
- Instrumentação com quatro nomes fictícios e estados distintos nos dois temas: dimensões iguais, alinhamento horizontal, sem legenda repetida, transição pendente/desabilitada e retorno ao último estado confirmado. Não acessa roteador físico.

- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52606538150): 145 unitários Android, CI backend e DOM do roteador aprovados; lint 0 erros (27 debug, 38 staging); auditoria de permissões e isolamento aprovada.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52606538206): 6 testes, 0 falhas/erros/skips, incluindo teste isolado dos cards nos temas claro/escuro e regressões de sessão, WebView, autorização e VPN. Rodadas anteriores detectaram erro de inicialização dos insets e problemas da instrumentação; corrigidos antes da aprovação.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52606482007): o APK exato foi instalado por cima da 0.9.5, versão 17 e coexistência da variante local confirmadas. SHA-256 `ad959054ea5df96d1baa0bb60268ff99ea2f5d3530a933b0eb32757fae73e0a9`, 9.805.223 bytes. Certificado original, alinhamento, integridade ZIP e identidade de todas as 126 entradas de payload com artefato final conferidos.

### 0.9.7 — sessão de roteador e refinamento visual
- Critério: Voltar/reabrir no mesmo Wi-Fi conserva a sessão autenticada em memória quando válida; não reutilizar cookies após mudança de rede/AP reconhecido, expiração, processo novo ou Sair. A leitura real do roteador continua obrigatória antes de habilitar controles. Se o roteador expirar, a credencial opcional previamente salva no cofre é usada uma vez; Sair suspende entrada automática até autenticação deliberada. Sem senha persistida em texto claro ou transmissão ao servidor.
- O botão Entrar e lembrar senha continua explícito; após permissão precisa voltar ao mesmo formulário, tenta salvar somente após confirmação de login. Login manual permanece disponível.
- Testes: lease em Java, cofre/opt-out na instrumentação e cores verde/vermelha de ícone em cards de fixture nos dois temas; regressões de rede familiar e roteador preservadas. Validar reabertura real no Samsung, inclusive com permissão negada e depois de sair.

- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52611200767): Android, backend e DOM sintético do ZTE aprovados, inclusive teste process-only de lease e troca de rede; guarda de manifesto e isolamento aprovada.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52611200703): 6 testes, 0 falhas, erros ou skips; cofre e suspensão do login automático após Sair; cores do ícone capturadas nos temas claro/escuro; regressões de entrada, WebView e controle familiar.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52612061020): APK exato 0.9.7 instalado sobre 0.9.6 com a variante local ainda presente, versionCode 18. SHA-256 `8c0c873ca1ab42d2c03d44907f5bd93ef069d1e362f6cbbbf1ec6beee7deae55`, 9.809.711 bytes; certificado original e 131 entradas de payload verificadas.

### 0.9.8 — refinamento da autenticação ZTE
- Fundo nativo e WebView usam o tema imediatamente, formulário só aparece após estilização ou fallback limitado. Sem alterar credenciais, fluxo do painel, ações ou segurança.
- CSS de login tratamento de wrappers/branco legado, cabeçalhos decorativos conhecidos, campos e contraste nos dois temas; alertas e ações permanecem acessíveis, e a opção Formulário original restaura DOM sem estilo.
- Testes DOM/WebView verificam faixa branca de fixture, tema escuro/claro, preservação de aviso, identidade dos campos, restauração, autenticação sintética original, sessão e controle familiar. Não representa todos os firmwares; confirmar no ZTE físico.

- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52613758187): Android, backend, 34 testes DOM do ZTE e verificação de manifesto aprovados.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52613758253): 6 testes, 0 falhas/erros/skips, incluindo fundos escuro/claro, faixa decorativa, aviso preservado, login original e regressões de controle.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52615398859): APK exato 0.9.8 instalado sobre 0.9.7 com variante normal preservada. VersionCode 19, SHA-256 `00e3cf4dd91bc61c3fa37a7a0dbca88bd1b1fc33f15c31910610ab7e0ed59d69`, 9.809.711 bytes. Certificado original e 131 entradas de payload verificados.

### 0.9.9 — acesso familiar Pure Neon
- Botão primário reutilizável para os modos local e familiar: gradiente aprovado, ícone em linha, largura integral, altura mínima 48dp, estado desabilitado legível e sem gradiente.
- Tela de credencial temporária com card de mesma superfície, entrada protegida, consentimento alinhado e ação Voltar; credencial transitória apagada ao sair. Consentimento e credencial continuam obrigatórios.
- Instrumentação verifica largura e alinhamento botão/campo, gradiente e habilitação condicionada nos dois temas, sem submeter dados reais nem contactar servidor para o login do teste.

- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52616506225): Android, backend, DOM do roteador e auditoria do manifesto aprovados.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52616506251): 7 testes, 0 falhas/erros/skips, incluindo teste real de layout/gradiente/consentimento nos dois temas; nenhum envio de credencial no cenário visual.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52617326380): APK exato instalado por cima de 0.9.8 e coexistência normal confirmada, versionCode 20. SHA-256 `dc4126542f6b5bd5aa0cedbaba2ad53ee2e752f83196371fd81c06603676e24e`, 9.809.711 bytes; certificado original, alinhamento e 131 entradas de payload verificados.


### 0.10.0 — login e navegação simplificados
- Removidos os controles redundantes Opções de login e Formulário original; renderização automática e fallback limitado mantêm o formulário utilizável. Voltar e Sair preservam sua semântica de navegação e encerramento de sessão, com feedback de toque sem moldura. Ação de lembrar senha usa cores/ícone Pure Neon; remoção deliberada de dados salvos permanece disponível.
- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52623396583): 145 testes unitários Android, 34 DOM do ZTE, testes backend e auditoria de manifesto aprovados; lint 0 erros.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52623396606): 7 testes, 0 falhas, erros ou skips; regressões de WebView, cofre e suspensão de login, navegação no gateway não suportado, botões, acesso familiar e VPN. Não substitui validação visual no roteador físico.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52624312847): atualização exata sobre 0.9.9 e coexistência com variante normal, versionCode 21. SHA-256 `e53fe820694f5a98a4c77dd2a284f3cfea95fcff57f2e354c25503ce84b1e570`, 9.809.711 bytes. Certificado original, alinhamento e 131 entradas de payload verificados.


### 0.10.1 — login nativo e espelhamento de teste
- Fachada nativa com dois campos e único Entrar: confirmação opcional de armazenamento, dados transitórios não salvos em Bundle, verificação de origem/formulário antes do envio e fallback para login original caso haja verificações adicionais. Voltar do Android substitui botão redundante. Captura voluntária de telas não sensíveis, com proteção antes de digitar os campos privados e nas telas de credencial/convite.
- [CI de verificação](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52629403033): 145 unitários Android, 36 DOM ZTE, backend e auditoria de manifesto aprovados.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52629402914): 8 testes executados, 0 falhas/erros/skips, BUILD SUCCESSFUL; prova do formulário nativo, alternância da proteção de janela, gateway não suportado, WebView, cofre e VPN. O job terminou com falha exclusivamente na etapa posterior de exportação dos PNGs após desinstalação pelo Gradle, corrigida em workflow separado. Primeira rodada havia detectado falha de atualização da janela segura; corrigida e retestada antes da entrega.
- [Prévia visual isolada](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52630616261): 1 teste aprovado e captura de componente nativo vazio nos dois temas, inspecionada; nenhum dado real. Código produtivo idêntico ao testado no emulador anterior; apenas teste e workflows foram ajustados para exportação.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52630146607): APK exato 0.10.1 instalado por cima de 0.10.0 e coexistência normal, versionCode 22. SHA-256 `bf66805f106ecc613868ecb5a135ac82675ea59a3821876002177e0daa603d0b`, 9.826.095 bytes. Certificado original, alinhamento e 131 entradas de payload verificados.
- Validação física: aparência e autenticação reais no ZTE, persistência ao voltar, Sair e espelhamento pelo Vincular ao Celular continuam pendentes.


### 0.10.2 — refinamento visual da entrada
- Botões principais com superfície, gradiente, ripple e entrada alinhados à mesma geometria; chevron à direita nos cards de navegação; card de espelhamento harmonizado. Rótulo Meu Wi-Fi no card, tela de roteador e painel. Componente nativo de login 0.10.1 preservado, conforme aprovação visual do usuário.
- [CI de verificação](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52633274405): Android, backend, DOM do ZTE e manifesto aprovados.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52633274451): 8 testes, 0 falhas/erros/skips, incluindo uniformidade vertical do gradiente, altura e largura das ações de entrada em ambos os temas, consentimento, privacidade do espelhamento, roteador e VPN.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52634376006): APK exato 0.10.2 instalado sobre 0.10.1, coexistência com normal confirmada, versionCode 23. SHA-256 `0d87815f259fa822c79a0017a8010067b2e4371acc1cfaecb3aebb44d5219c2c`, 9.826.095 bytes. Certificado original, alinhamento e 131 entradas de payload verificados.


### 0.10.3 — títulos, Meu Wi-Fi e espelhamento familiar
- Acesso ao roteador aprovado preservado; título Controle seu Wi-Fi, card Meu Wi-Fi com ação única primária, ações secundárias discretas e aviso de HTTP local. Estado do gateway não implica compatibilidade. Os campos privados familiares ativam a proteção de captura ao focar ou digitar, e os convites emitidos mantêm proteção.
- [Verificação final](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52636938765): 145 unitários Android, backend, DOM do ZTE e auditoria do manifesto aprovados.
- [Emulador Android 15](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52636938853): 8 testes, 0 falhas, erros ou skips, incluindo proteção de janela com credencial, navegação Meu Wi-Fi, WebView, cofre, VPN e regressões visuais.
- [Atualização Android 12](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52637641475): APK exato atualizado sobre 0.10.2, coexistência da variante normal, versionCode 24. SHA-256 `26d9bb0d21611b97688bda69a5677cd5e254925ccfb282e49620e120dd533bd9`, 9.826.095 bytes, certificado original, alinhamento e 131 entradas de payload verificados.
