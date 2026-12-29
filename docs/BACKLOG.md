# Roadmap de engenharia

## Sprint 0 — Kickoff
- [x] Preservar design Stitch, requisitos, arquitetura e projeto Kotlin/Compose; separar do app ZTE.
- [x] Domínio da cota, compilação Android inicial e prévia web responsiva.

## Sprint 1 — Núcleo local
- [x] Cota persistente, observação de acesso Wi-Fi, tela e ciclo de vida.
- [x] VPN local consentida, serviço visível, liberação por parada e falha segura.
- [x] PIN do responsável, verificador local, sessão única do responsável e limitação de tentativas.
- [x] Relato de Edson: medição de 1 minuto e teste de bloqueio/liberação no Samsung.
- [ ] Gate físico: repetir VPN/4G/5G, perda do Wi-Fi, revogação, meia-noite e reinício na versão consolidada.

## Sprint 2 — Limites avançados
- [x] Pausa manual protegida por PIN; retirada mantém as outras regras.
- [x] Agendamento semanal, passagem da meia-noite, persistência e pausa na contagem enquanto bloqueio aplicado.
- [ ] Validar horários e pausa em rede real; revisar bateria, recuperação e acessibilidade.

## Sprint 3 — Fluxo nativo e modo familiar
- [x] Quatro telas reais, temas e ícones.
- [x] Histórico local minimizado por sete dias e limpeza com PIN.
- [x] Contrato de convite e revisões, API e RLS, testes SQL/HTTP em memória e loopback.
- [x] CI público Android e backend; teste instrumentado em emulador de navegação/PIN.
- [x] Modo supervisionado local e aviso de tempo; cenário instrumentado passou em Android 35.
- [x] Usuário confirmou funcionamento da 0.7 no Samsung; solicita PIN único por sessão.
- [x] Sessão protegida, cadeado em todas as abas e bônus flexível validados no emulador 0.8.
- [x] 0.9.1: entrada, Home e modo supervisionado separados, validar no Samsung.
- [x] Perfis familiares e vínculo a aparelhos testados no backend local (33 casos).
- [x] Provisionar ambiente de staging Neon dedicado gratuito e validar HTTPS com dados fictícios; isolamento e chave de implantação revogada.
- [x] Variante de laboratório com identidade temporária, convite, dupla confirmação e revogação; teste integrado com API real local.
- [ ] Login comercial verificado e identidade permanente do aparelho.
- [x] Sincronizar regras/painel via API, exibir enviado x confirmado; validar VPN e canal de gestão em emulador com API real local.
- [x] Validar instalação, pareamento consentido, publicação e confirmação de regra, pausa e liberação reais no Samsung de um adulto com API Neon (laboratório de um Android físico + responsável simulado).
- [ ] Validar dois aparelhos Android físicos distintos; cenários offline, revogação, latência e energia.
- [x] Decisão de produto: somente Android; um APK, dois modos de uso: Wi-Fi doméstico via roteador compatível e supervisão em qualquer Wi-Fi.
- [x] Laboratório 0.9.4: escolha dos modos, convite validado com Colar, espera após aceite, cards remotos por aparelho e aro de cota supervisionado; controles de roteador ainda em preparação.
- [ ] Validar visual e usabilidade do laboratório 0.9.4 em Samsung, com responsável e supervisionado; integração comercial em APK único.
- [x] Integrar primeiro adaptador local ZTE F670L no laboratório 0.9.5: gateway candidato, identificação de firmware, login criptografado por Wi-Fi, ciclo de leitura/aplicação/releitura de regra, cards Pure Neon e painel original para criar regras manualmente. Testes DOM e WebView Android aprovados.
- [x] Receber confirmação inicial do testador de funcionamento do ZTE físico na 0.9.5.
- [x] Refinar 0.9.6 com cards Pure Neon, ícone Wi-Fi, toggles padronizados sem legenda duplicada e feedback explícito após confirmação da regra; testes Android 15 e atualização Android 12 aprovados.
- [ ] Completar validação no roteador físico autorizado, com regra de teste isolada, login salvo, troca de rede, confirmação de bloqueio/liberação em aparelho próprio e restauração dos estados. Não afirmar compatibilidade comercial antes dessa prova.
- [ ] Criar e validar adaptadores adicionais por fabricante/modelo/firmware, sem prometer compatibilidade universal nem cota cumulativa do roteador.

## Sprint 4 — Comercialização
- [x] Pure Neon aprovado por Edson: contraste, duas paletas e interface compacta.
- [x] Pure Neon implementado; testes de interface, PIN, cota, VPN e alternância de rede passaram em emulador.
- [ ] Confirmar visual e fluxo no Samsung (0.9).
- [ ] Testar acessibilidade, segurança, energia, transições e recuperação no mundo real.
- [ ] Revisar políticas da Google Play para VPN e controle parental, consentimento, política de dados, requisitos de teste, nome e compra única PRO planejada.
- [ ] Definir hospedagem de uso comercial, chaves de produção, suporte, testes fechados e autorização de publicação.
- [ ] Preparar comunicação comercial baseada em funcionalidades validadas: vídeo curto mostrando os dois modos, lista de roteadores compatíveis, capturas reais, onboarding em poucos passos, feedback de famílias voluntárias e página Google Play.

**Critério:** desenvolvimento concluído significa código e evidência técnica. Validação física, segurança de produção, implantação e lançamento são gates separados.

- [x] 0.9.7: preservar sessão ao voltar, proteger logout, login opcional persistente, cores de Wi-Fi e botões harmonizados; CI aprovada.
- [ ] Retestar Voltar, Sair e lembrar senha no ZTE físico, sem afetar regras de terceiros.

- [x] 0.9.8: login com tema Pure Neon completo e faixas decorativas tratadas, sem alterar autenticação; testes aprovados.
- [ ] Conferir visual de login no ZTE físico do testador.

- [x] 0.9.9: componente primário reutilizável, acesso familiar padronizado e provas claro/escuro/consentimento aprovadas.

- [x] 0.10.0: simplificar login ZTE, padronizar ação de lembrar senha e retirar molduras de navegação; regressões e atualização Android 12 aprovadas.
- [ ] Validar aparência do login, Voltar e Sair na rede doméstica, mantendo as regras atuais.

- [x] 0.10.1: login nativo sem adornos do firmware, consentimento de armazenamento ao entrar, navegação Android e espelhamento voluntário de telas não sensíveis; testes e prévia visual aprovados.
- [ ] Validar login nativo no ZTE real e espelhamento/prints no Samsung; confirmar recuperação automática e Sair sem mudar regras.

- [x] 0.10.2: padronizar botões e card de espelhamento; seta à direita; Meu Wi-Fi; registrar Design System aprovado.
- [ ] Validar tela inicial e Meu Wi-Fi no aparelho; depois continuar revisão por tela, preservando o login aprovado.

- [x] 0.10.3: títulos refinados, Meu Wi-Fi minimalista e espelhamento familiar sem expor credenciais; regressões e atualização aprovadas.
- [ ] Validar telas revisadas e espelhamento familiar no Samsung; confirmar comportamento físico do login ZTE sem mudar regras de terceiros.
