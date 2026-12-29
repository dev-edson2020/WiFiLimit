# Pure Neon — identidade aprovada em 29/12/2026

## Princípios
- Um foco por tela; sem molduras decorativas ou títulos duplicados. Texto curto, detalhes sob demanda.
- Tema escuro padrão: preto AMOLED, azuis luminosos com ciano. Claro: branco gelo, cinza-azulado, azul elétrico. Mesma estrutura e navegação.
- Identidade de família: Meu Plantão usa azul-marinho/azul/ciano; Interview Assistant usa azul/ciano. Pure Neon mantém esta linguagem com preto mais profundo.
- Verde comunica conectividade confirmada; vermelho comunica bloqueio real ou erro. Aguardando e inseguro não aparecem como sucesso.
- Área dos pais preserva PIN único por sessão; bloqueio manual fica em Ajustes. VPN exige consentimento. O modo supervisionado não exibe controles privilegiados.
- Tamanho de toque mínimo 48dp; fonte ampliada e telas menores podem rolar para garantir acesso. Em condições normais, as ações prioritárias cabem na viewport.

| Papel | Escuro | Claro |
|---|---|---|
| Fundo | #030406 | #F8FBFF |
| Superfície | #0D131C | #EDF3F9 |
| Primário | #1687FF | #0869EE |
| Ciano do aro | #28CAFF | #00A7E7 |
| Texto | #F8FBFF | #10233E |
| Estado livre | #4AF7A8 | #087344 |
| Erro/bloqueio | #FF7184 | #C8213E |

## Componentes
Aro circular de cota com números grandes e barra de navegação de quatro abas; controles alternáveis de estado; agrupamentos sem contorno decorativo; ações principais em gradiente; detalhes em diálogos; ícones lineares de 24dp. Protótipos HTML das quatro telas em dark.html e light.html (dados ilustrativos).

### Alinhamento obrigatório dos cards
- Atalhos em grade: os ícones, títulos e subtítulos compartilham o eixo horizontal central; textos também centralizados quando quebram linha. Cards irmãos com largura, altura, margens e espaçamento iguais, sem cortar texto.
- Cards de configuração e ações em lista: ícone à esquerda, título/subtítulo alinhados pelo mesmo eixo esquerdo, com alinhamento vertical central do grupo e ação à direita. Não centralizar um elemento isoladamente.
- Verificar alinhamento e dimensões de todos os elementos nos temas claro e escuro antes de entregar capturas ou publicar APK.

### Toggles padronizados
- Usar exclusivamente `PureToggle` para controle, pausa, agendamento, tema, supervisão e novos switches.
- Trilha cápsula de 52 × 30 dp; círculo de 22 dp em todos os estados; toque de 56 × 48 dp. A posição muda, nunca o tamanho ou formato.
- Ligado: azul elétrico e círculo branco. Desligado: cinza-azulado. Indisponível: tons reduzidos, mesma geometria, sem clique. Verde/vermelho continuam reservados ao estado funcional confirmado da rede, não ao desejo do usuário.
- Sem valor otimista independente: o toggle recebe o estado real da camada responsável. Sem redefinir switch em cada tela.
- Validar dimensões, estados, acessibilidade e captura nos dois temas.

## Fluxo
Início → controle/pausa, tempo extra; Limites → alterar cota, ativar descanso, editar dias/horário, histórico; Rede → status verdadeiro, detalhes técnicos, roteador; Ajustes → tema, PIN, modo supervisionado, ajuda, PRO (em planejamento), ferramentas internas só no debug. Bloquear área responsável → tela supervisionada → PIN para desbloquear.
