# WiFi Limit — Design System aprovado

## Referência principal: acesso ao roteador

**Status: aprovado por Edson Meira em 29/12/2026 às 20h07 (Brasília).** Validação visual em aparelho Samsung S10+ espelhado no notebook, versão 0.10.1-alpha01-staging. O responsável considerou a tela perfeita e solicitou que suas características fossem a referência das demais telas. Esta aprovação é de design, não comprova autenticação ou funcionalidades físicas.

- Componente aprovado: [RouterLoginView.java](../app/src/staging/java/br/com/edson/wifilimit/router/RouterLoginView.java) e cabeçalho/rodapé em [RouterActivity.java](../app/src/staging/java/br/com/edson/wifilimit/router/RouterActivity.java).
- Revisão exata aprovada: `c10f2b03594aaaf8683fdbb9dbddf72e9d98ccd8`.
- A captura pessoal de validação não é publicada. O teste visual anterior exportou o componente vazio e sem dados reais nos dois temas.
- Não alterar a tela de referência por preferência momentânea. Mudanças futuras precisam preservar esta identidade; novas telas passam por validação visual individual.

### Paleta Pure Neon

| Token | Escuro (padrão) | Claro |
|---|---|---|
| Fundo/base e campos | `#030406` | `#F8FBFF` |
| Superfície do card | `#0D131C` | `#EDF3F9` |
| Texto principal | `#F8FBFF` | `#10233E` |
| Texto secundário/hint | `#AAB7C8` | `#52647B` |
| Acento/ícone/foco | `#28CAFF` | `#0869EE` |
| Fundo do ícone | `#102A4A` | `#DCEAFF` |
| Borda neutra dos campos | `#34455A` | `#C6D5E5` |
| Botão primário — degradê | `#0875FA → #26C3FF` | `#075FDD → #0079B5` |
| Texto sobre botão | `#04111F` | `#FFFFFF` |
| Erro | `#FF7184` | `#B91C3B` |

Manter verde de confirmação e vermelho de bloqueio para estados reais, sem transformar toda a tela em uma coleção de cores. Não usar branco brilhante como faixa decorativa em tema escuro.

### Tipografia e geometria da referência

- Fonte nativa sans-serif; título central **22sp**, bold; subtítulo **14sp**, regular; rótulos **13sp**, bold; entradas e ação principal **16sp**. Rodapé **12sp**, discreto.
- Margem horizontal externa da Activity: **16dp**, respeitando insets do sistema. Card centralizado verticalmente; conteúdo interno **20dp** lateral, **24dp** superior, **20dp** inferior. Cantos **20dp**, sem sombra forte nem borda pesada.
- Ícone principal: símbolo de roteador da marca WiFi Limit, bloco **58 × 58dp**, cantos **18dp**, padding **12dp**, centralizado acima do título. Ícone ciano no tema escuro e azul no claro.
- Campos: largura integral do conteúdo, altura mínima **52dp**, cantos **12dp**, borda **1dp** somente no campo, padding horizontal **14dp**, vertical **12dp**. Rótulo alinhado à esquerda com distância **6dp**; campos separados por **16dp**. Foco em azul/ciano, senha mascarada.
- Botão principal: largura idêntica aos campos, altura mínima **52dp** nesta tela (mínimo acessível geral 48dp), cantos **16dp**. Degradê contínuo da esquerda para a direita, texto centralizado, sem contorno, faixa interna ou ícone redundante. Um botão Entrar e confirmação opcional de lembrar somente após o toque.
- Cabeçalho: logo da marca e nome alinhados; não repetir botão Voltar quando Android já fornece a ação. Rodapé central, pequeno, sem competir com o conteúdo.
- Espaçamento em escala coerente de **4/8/12/16/20/24dp**; usar o tamanho real do componente quando o fluxo exigir. Evitar rolagens e descrições longas; rolagem só quando necessária para teclado/tamanho de tela.

### Aplicação nas demais telas

1. Priorizar uma ação principal por seção; controles secundários discretos. A seta é aceitável à direita em botões de navegação, não em ações simples.
2. Cards compartilham superfície Pure Neon, alinhamento, cantos e contraste. Usar ícones com o mesmo estilo de traço, tamanho e bloco de fundo, sem excesso de ornamentos.
3. Toggles usam o componente `PureToggle`, com geometria e cores consistentes; estado exibido apenas após confirmação real.
4. Português brasileiro, frases curtas, rótulos diretos. Nome aprovado do modo doméstico: **Meu Wi-Fi**. Evitar repetição de títulos e informações técnicas desnecessárias.
5. Tema escuro como padrão, tema claro equivalente em hierarquia e contraste. Respeitar fontes ampliadas, teclado, leitores de tela e áreas de toque mínimas.
6. Preservar as proteções de credenciais e a opção voluntária de espelhamento só para testes, sem expor dados sensíveis.

### Registro de validação

| Tela | Status | Observação |
|---|---|---|
| Acesso ao roteador | **Aprovada** | Referência visual de 0.10.1, tema escuro confirmado pelo usuário. |
| Demais telas | Em revisão | Aplicar a identidade, apresentar captura e aguardar feedback; não marcar aprovadas sem confirmação. |

### Revisão 0.10.2 (em validação)
Ações principais usam uma única superfície arredondada, sem faixa retangular interna; gradiente e interação compartilham a forma. As setas de navegação ficam à direita. O card Espelhar para testes adota a mesma superfície e borda dos cartões principais. O nome Meu Wi-Fi foi padronizado. Nenhuma alteração no login nativo aprovado. Aguardar validação de Edson das demais telas antes de marcar como aprovadas.

### Próximo lote — tela Meu Wi-Fi (em validação)
Card central de 20dp, mesma superfície do login, ícone de roteador centrado em bloco 58dp, IP e estado discretos. Acessar roteador é a ação principal; Atualizar rede e Painel original são ações secundárias sem molduras. Manter aviso de HTTP local e compatibilidade só confirmada depois de autenticar. Não confundir detecção do IP com suporte real ao roteador. Edson aprovou a direção de simplificação em 29/12 às 20h23; a implementação visual será validada na próxima versão.

### Espelhamento do controle familiar (em validação)
A opção de espelhamento do Laboratório permite exibir a entrada familiar vazia e as telas de teste sem credenciais ou convites. Proteção de captura é ativada antes de focar/digitar credenciais e códigos, durante autenticação e enquanto houver convite emitido. Mantém-se desativada por padrão e a autenticação real não é alterada. Conferir espelhamento no Samsung após validação automatizada.

### Acesso familiar (proposta aprovada, implementação em validação)
Edson aprovou em 29/12 às 20h38 a adaptação ao login ZTE: card centralizado com ícone acima do título Controle familiar, campo alinhado, consentimento curto preservando dados enviados e ação Entrar sem ícone de chave. Remover aviso redundante, manter qualquer diagnóstico real. Antes de novas instalações, mostrar captura real no emulador para validação visual; não marcar a tela como aprovada antes da confirmação do usuário.

- Refinamento solicitado em 29/12 às 20h51: consentimento familiar com frase curta, ícone de informação acessível abre detalhes do envio de regras, consumo e estado. Manter transparência sem poluir a tela principal. Ajustar contraste das barras de sistema em modo claro.

### Meu Wi-Fi — referência visual consolidada de 29/12/2026, 23h26 BRT

**Aprovada por Edson:** prévia com IP abaixo do modelo, cabeçalho leve, botão Atualizar tonal, título Dispositivos e ação Gerenciar bloqueios. A lista mantém cartões de aproximadamente 84dp de altura, cantos 20dp, margem 18dp, espaço 12dp, ícones de Wi-Fi centralizados em bloco 48dp e toggle único. Nome em peso médio/semibold, estado em regular. Priorizar a mesma linguagem visual nas telas Limites, Minha família, início e ajustes; nenhuma das outras telas é automaticamente aprovada.

- Claro: fundo #F8F9FC, superfície #EDF1F5, texto #182B43, secundário #596A7E, azul #286CB6, contorno #D7DFEA. Desbloqueado #3C755C sobre #E2F0E8; bloqueado #AA4855 sobre #F2E4E7; agendamento #5D6F85 sobre #E3EAF3.
- Escuro: fundo #030406, superfície #101720, texto #E6ECF4, secundário #A5B2C2, azul #83BCD9, contorno #304052. Desbloqueado #8FC5AA sobre #19352B; bloqueado #E2A0A9 sobre #35242C; agendamento #A5B2C2 sobre #253244.
- IP real da conexão/roteador validado, nunca valor fixo ou IP externo; se não disponível, indique indisponível. Não divulgar MAC/credenciais.
- Rótulos desejados: Desbloqueado, Bloqueado, Agendado. Analisar semanticamente antes de implementar: a regra ativa não implica bloqueio efetivo no horário atual; confirmar todos os dias/horários da política e não presumir relógio do roteador. Quando não for possível determinar bloqueio atual, use “Bloqueio programado” ou “Estado não confirmado” e preserve o aviso de horários. A lista é de alvos gerenciados por regras, não inventário de aparelhos conectados; não inferir uma contagem de dispositivos físicos a partir de regras.
- A aprovação é visual das prévias claro/escuro; as funções e a segurança do roteador permanecem inalteradas até implementação e testes. Não publicar nem gerar APK até a solicitação expressa.

### Aprovação das telas principais — 29/12/2026, 23h31 BRT

Edson aprovou as prévias de Início, Limites (claro/escuro), Minha família, modo supervisionado, Minha rede e Ajustes e autorizou sua aplicação. O layout da família usa cartões de 84dp, círculos percentuais compactos, nome e tempo restantes alinhados e toggle de pausa à direita (sem repetir rótulos por cartão). A ação Gerenciar família reúne criar perfil e vincular aparelho, preservando a confirmação do responsável. Os cards de limites mostram porcentagem e tempo real, limite diário, tempo extra, horários e histórico. Os controles devem manter área de toque acessível, estados pendentes/indisponíveis distintos e transparência sobre a proteção. A seção Minha rede exibe IP local/gateway somente quando conhecidos. Não confundir a lista do roteador com aparelhos conectados: só alvos gerenciados.

O agendamento do adaptador ZTE é classificado localmente no documento sem transferir horário bruto nem MAC: apenas horário válido, contínuo e explicitamente 00:00–24:00 todos os dias habilita a apresentação “Bloqueado”; intervalos válidos que não cobrem explicitamente todo o dia exibem “Agendado”; configuração ambígua exibe “Bloqueio ativo”. A operação usa a regra confirmada pelo roteador, não garante conectividade real do aparelho. O controle local e a API remota não foram modificados por esta revisão visual.
