---
name: "WiFi Limit — Design System"
description: "Dark-first Material 3 design system for WiFi Limit, a Brazilian parental internet control app with matte black surfaces, electric blue, deep violet, cyan, neon mint, and soft lilac accents, plus a matching light mode."
---

## Overview

WiFi Limit é um aplicativo brasileiro de controle parental de uso ativo acumulado em qualquer rede Wi-Fi (em casa e fora), projetado para dar tranquilidade aos pais e previsibilidade às crianças e adolescentes. O contador pausa automaticamente quando a tela está bloqueada ou apagada, renova diariamente e mantém os dados móveis fora do limite. O modo instalado no Android da criança é o modo principal; o controle por roteador é secundário e opcional, limitado a redes e modelos compatíveis. A personalidade visual combina **autoridade serena** com **tecnologia acessível**: superfícies escuras em preto fosco (*matte black*, `#11131C` / `#1D1F28`) reduzem a fadiga visual no uso noturno, enquanto acentos em azul elétrico, violeta profundo, ciano, menta e lilás comunicam estado, tempo restante e controles claros.

O sistema segue os princípios do **Android Material 3** com hierarquia por camadas tonais, grade de `4dp`/`8dp`, margens de `20dp`, raios de `16dp`/`20dp`/`24dp`, alvos de toque mínimos de `48dp`, contraste WCAG AA, gradientes discretos apenas em elementos de destaque (logotipo, anéis de progresso e WiFi Limit PRO) e tipografia legível (`Red Hat Display` + `Commissioner`, `Source Code Pro` apenas para parâmetros técnicos). Inclui um **modo claro completo** para uso diurno.

## Colors

A paleta é orientada ao modo escuro (*dark-first*) com equivalência semântica completa no modo claro. Os papéis funcionais de status (`success`, `warning`, `error`) permanecem separados dos acentos de marca (`neon-mint`, `soft-lilac`, `tertiary` ciano).

- **Primary (Electric Blue):** Ação principal, botões de destaque, foco de navegação e controles de acesso.
- **Secondary (Deep Violet):** Perfis individuais, recursos de rotina parental e gradientes de assinatura Premium.
- **Tertiary (Cyan):** Telemetria de rede, velocidade de download/upload, SSID e diagnósticos do roteador.
- **Neon Mint & Soft Lilac:** Acentos de estado ativo online (`neon-mint`) e etiquetas suaves de agenda/categoria (`soft-lilac`).

```yaml
colors:
  light:
    primary: "#004AC6"
    on-primary: "#FFFFFF"
    primary-container: "#2563EB"
    on-primary-container: "#EEEFFF"
    secondary: "#712AE2"
    on-secondary: "#FFFFFF"
    secondary-container: "#8A4CFC"
    on-secondary-container: "#FFFBFF"
    tertiary: "#005E6E"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#00788C"
    on-tertiary-container: "#D7F6FF"
    error: "#B91A24"
    on-error: "#FFFFFF"
    error-container: "#FFDAD7"
    on-error-container: "#930013"
    background: "#FAF8FF"
    on-background: "#191B24"
    surface: "#FAF8FF"
    surface-dim: "#D9D9E6"
    surface-bright: "#FAF8FF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F3F2FF"
    surface-container: "#EDEDFA"
    surface-container-high: "#E7E7F4"
    surface-container-highest: "#E1E1EF"
    on-surface: "#191B24"
    surface-variant: "#DFE1F4"
    on-surface-variant: "#434655"
    outline: "#737686"
    outline-variant: "#C3C6D7"
    inverse-surface: "#2E303A"
    inverse-on-surface: "#F0F0FD"
    inverse-primary: "#B4C5FF"
    shadow: "#000000"
    scrim: "#000000"
    neon-mint: "#006C47"
    on-neon-mint: "#FFFFFF"
    neon-mint-container: "#53FEB4"
    on-neon-mint-container: "#002112"
    soft-lilac: "#6251A6"
    on-soft-lilac: "#FFFFFF"
    soft-lilac-container: "#E7DEFF"
    on-soft-lilac-container: "#1E0160"
    warning: "#855300"
    on-warning: "#FFFFFF"
    warning-container: "#FFDDB8"
    on-warning-container: "#2A1700"
    success: "#006C49"
    on-success: "#FFFFFF"
    success-container: "#6FFBBE"
    on-success-container: "#002113"
  dark:
    primary: "#B4C5FF"
    on-primary: "#002A78"
    primary-container: "#2563EB"
    on-primary-container: "#EEEFFF"
    secondary: "#D2BBFF"
    on-secondary: "#3F008E"
    secondary-container: "#6001D1"
    on-secondary-container: "#C9AEFF"
    tertiary: "#4CD7F6"
    on-tertiary: "#003640"
    tertiary-container: "#00788C"
    on-tertiary-container: "#D7F6FF"
    error: "#FFB3AD"
    on-error: "#68000A"
    error-container: "#930013"
    on-error-container: "#FFDAD7"
    background: "#11131C"
    on-background: "#E1E1EF"
    surface: "#11131C"
    surface-dim: "#11131C"
    surface-bright: "#373943"
    surface-container-lowest: "#0C0E16"
    surface-container-low: "#191B24"
    surface-container: "#1D1F28"
    surface-container-high: "#282933"
    surface-container-highest: "#32343E"
    on-surface: "#E1E1EF"
    surface-variant: "#434655"
    on-surface-variant: "#C3C6D7"
    outline: "#8D90A0"
    outline-variant: "#434655"
    inverse-surface: "#E1E1EF"
    inverse-on-surface: "#2E303A"
    inverse-primary: "#0053DB"
    shadow: "#000000"
    scrim: "#000000"
    neon-mint: "#26E19A"
    on-neon-mint: "#003823"
    neon-mint-container: "#005234"
    on-neon-mint-container: "#53FEB4"
    soft-lilac: "#CCBEFF"
    on-soft-lilac: "#342074"
    soft-lilac-container: "#4A388C"
    on-soft-lilac-container: "#E7DEFF"
    warning: "#FFB95F"
    on-warning: "#472A00"
    warning-container: "#653E00"
    on-warning-container: "#FFDDB8"
    success: "#4EDEA3"
    on-success: "#003824"
    success-container: "#005236"
    on-success-container: "#6FFBBE"
```

## Typography

A hierarquia tipográfica usa **Red Hat Display** para títulos e métricas circulares de tempo, **Commissioner** para interface, rótulos e textos explicativos em português brasileiro (com excelente suporte a acentuação e alta legibilidade em telas móveis), e **Source Code Pro** para endereços IP, MAC, DNS e credenciais de rede. Todos os ícones utilizam **SVGs inline minimalistas no estilo Lucide** (`stroke-width: 1.75`, pontas e junções arredondadas), sem depender de fontes de ícones externas. Números de tempo, velocidade e contagem usam `tabular-nums`.

```yaml
typography:
  display-lg:
    fontFamily: "Red Hat Display"
    fontSize: 40px
    fontWeight: 700
    lineHeight: 46px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Red Hat Display"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Red Hat Display"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Red Hat Display"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Red Hat Display"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Commissioner"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: "Commissioner"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0.1px
  body-md:
    fontFamily: "Commissioner"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.15px
  label-lg:
    fontFamily: "Commissioner"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Commissioner"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.3px
  label-sm:
    fontFamily: "Commissioner"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.3px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
```

## Layout & Spacing

O aplicativo é projetado nativamente para **Android mobile em proporção 9:20** (`390px` de largura base, altura mínima de tela `867px`–`884px`), com margem lateral generosa de `20px` (`page-margin`), barra de status superior Android integrada, cabeçalho contextual ou de marca e barra de navegação inferior Material 3 (`Navigation Bar`) com 4 destinos principais (*Início*, *Dispositivos*, *Limites*, *Ajustes*). O ritmo espacial segue múltiplos estritos de `4px` e `8px`.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 28px
  page-margin: 20px
```

## Elevation & Depth

A profundidade é construída principalmente por **camadas tonais Material 3** (`surface-container-lowest` → `surface-container-low` → `surface-container` → `surface-container-high`) combinadas com **bordas sutis translúcidas** (`outline-variant` com baixa opacidade). Em vez de sombras pesadas que desaparecem no preto fosco, cartões ativos de dispositivos online ou anéis de progresso utilizam **brilho sutil colorido** (*ambient glow*) em azul elétrico, menta neon ou ciano, e o modo claro aplica sombras difusas suaves para manter o mesmo senso de elevação refinada.

## Shapes

Os cantos seguem uma linguagem acolhedora e moderna de **cartões amplamente arredondados** (`16px` a `24px`), botões em pílula (`9999px`) ou cantos suaves (`16px`), e chips/badges totalmente arredondados. Elementos internos aninhados reduzem o raio proporcionalmente ao padding do contêiner pai.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

As transições são rápidas, precisas e táteis: alternâncias de acesso à internet (pausar/liberar dispositivo) respondem em `120ms`, transições de cartões e abas desaceleram suavemente em `240ms`, e indicadores circulares de tempo animam apenas `transform` e `stroke-dashoffset` / `opacity`. Respeita `prefers-reduced-motion`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 160ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Idioma e tom:** Português brasileiro integral, direto, acolhedor e transparente ("Tempo restante hoje", "Pausar Wi-Fi", "Dados móveis fora do limite"). Evita promessas não implementadas (sem iPhone, console, bloqueio remoto fora de casa via roteador ou filtros de apps/conteúdo não confirmados).
- **Capitalização:** *Sentence case* em títulos, botões e rótulos ("Configurar roteador", "Vincular Android").
- **Controles de ação:** Verbos claros com feedback de estado (pendente, confirmação ou erro sem alternância oscilante): "Pausar", "Liberar", "+15 min", "+30 min", "Salvar limites".
- **Formatos:** Horários em 24h (`21:30`), durações legíveis (`2h 00min`), datas em `DD/MM/AAAA` e plano **WiFi Limit PRO** em `R$ 19,90 (pagamento único)` — sem mensalidade, anuidade, assinatura, teste grátis, renovação ou menção a Família Plus.

## Accessibility & States

- **Alvos de toque:** Botões, links de ação, itens de navegação e controles interativos respeitam altura/largura mínima de `48px` (`48dp`).
- **Contraste e cor:** Contraste mínimo WCAG AA em ambos os modos (escuro `#11131C` / `#1D1F28` e claro `#FAF8FF` / `#EDEDFA`). Botão branco/claro somente sobre superfícies escuras com contraste suficiente.
- **Estados semânticos:** Sempre combinam ícone + texto (`Liberado`, `Pausado`, `Limite atingido`, `Desconectado`, `Proteção ativa`, `A verificar`).
- **Estados de interface:** Todas as telas de ação e rede preveem estados **pendente** (carregando), **vazio** (nenhum dispositivo ou roteador vinculado), **erro/incompatível** (falha de conexão com roteador opcional) e **confirmação** (via modal ou PIN parental).

## Navigation Map

- **Entrada & Onboarding:** `01. Splash` → `02. Onboarding 1` → `03. Onboarding 2` → `04. Onboarding 3` → `05. Login` ↔ `06. Cadastro` → `07. Painel da Família`.
- **Navegação Persistente (4 abas Material 3):**
  1. **Início** (`07. Painel da Família`) → abre `09. Detalhes do Dispositivo`, `13. Perfil do Usuário`, `16. Agendamento`, `18. Vincular Android`, `19. Visão da Criança`.
  2. **Dispositivos** (`08. Dispositivos Conectados`) → abre `09. Detalhes do Dispositivo`, `11. Configurar Roteador`, `12. Informações da Rede`, `18. Vincular Android`.
  3. **Limites** (`10. Limites de Tempo`) → abre `16. Agendamento`, `17. Controle Parental`.
  4. **Ajustes** (`14. Configurações`) → abre `13. Perfil do Usuário`, `17. Controle Parental`, `11. Configurar Roteador`, `15. Plano WiFi Limit PRO`.
- **Referência Modo Claro:** Versões lado a lado em modo claro de `07. Painel da Família` e `10. Limites de Tempo` no canvas.

## Components

Component implementations live as individual HTML sticker sheet files in `components/`. Each file contains the canonical, styled HTML components with `<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-secondary`, `button-icon`, `button-with-icon`, `button-destructive` (mínimo `48dp` de altura/alvo)
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `child-card`, `time-ring`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`, `input-field-pin`
- **Toggle** → `@components/toggle.html` — `toggle-standard`, `toggle-label`, `toggle-description`, `toggle-pending-error`
- **Navigation & Chips & Modals** → `@components/navigation.html` — `chip-status`, `chip-filter`, `nav-bar`, `modal-pin`, `modal-confirm`

## Do's and Don'ts

- **Do:** Usar exclusivamente tokens semânticos (`bg-dark-surface`, `text-dark-on-surface`, `bg-light-surface`) com suporte completo a alternância claro/escuro em cada tela.
- **Do:** Manter indicadores de estado sempre acompanhados de ícone + texto (`Liberado` / `Pausado` / `Limite atingido` / `Desconectado`) para acessibilidade além da cor.
- **Do:** Usar SVGs inline no estilo Lucide (`stroke-width="1.75"`) em vez de emojis ou fontes de ícone.
- **Do:** Garantir alvo de toque mínimo de `48dp` (`min-h-[48px]`, `w-12 h-12`) e corpo legível (`16px` / `body-lg`).
- **Don't:** Nunca usar preto puro `#000000` como fundo de tela; usar `#11131C` / `#0C0E16` (matte black profundo).
- **Don't:** Nunca prometer iPhone, console, bloqueio remoto fora de casa via roteador, filtros de YouTube/TikTok, DNS seguro, compatibilidade universal ou plano mensal/anual.
- **Don't:** Nunca inventar valores hexadecimais ou tamanhos arbitrários fora dos tokens definidos em `tailwind.config.js`.
