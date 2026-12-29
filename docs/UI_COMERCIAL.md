# Design comercial — WiFi Limit

## Objetivo
Produto brasileiro de controle parental focado no tempo de Wi-Fi e gestão autorizada do roteador. Priorizar simplicidade, segurança, responsividade e uma identidade reconhecível. A versão web atual é exclusivamente demonstrativa.

## Identidade
- Marca: roteador branco, fundo azul elétrico, sinal Wi-Fi e símbolo de pausa vermelho. Usar a geometria vetorial já aprovada.
- Cartões de acesso: lilás (dispositivos), laranja (roteador), ciano (acesso) e rosa (rede).
- Temas claro e escuro: preservar a identidade, contraste e legibilidade. Preferência visual salva localmente no navegador.
- Ilustrações vetoriais originais e leves: rede conectada, radar de dispositivos, segurança, uso familiar, qualidade do sinal e plano PRO. Sem imagens privadas, bibliotecas gráficas externas ou cópia de recursos de concorrentes.
- Iconografia: traço arredondado, formas simples, ícone branco em cartela colorida e área de toque confortável.

## Fluxos de prévia
1. Início: situação demonstrativa da rede, quatro atalhos, controle parental, cota circular e proposta PRO.
2. Dispositivos: buscar e bloquear/liberar exemplos; lista com ícones e estados textuais.
3. Roteador: condições de conexão e orientação de acesso.
4. Acesso seguro: etapas e limites administrativos.
5. Informação da rede: métricas fictícias claramente identificadas.
6. Limites: minutos diários, prévia de tempo adicional e bloqueio.
7. Vínculo Android: fluxo planejado com consentimento e código a implementar.
8. Modo filho: visão do exemplo, tempo restante e estado.
9. Sobre: progresso e próximos passos.
10. PRO: proposta de compra única por R$ 19,90, sem cobrança ativa.

## Comportamento responsivo
Desktop: barra lateral, páginas com cabeçalhos ilustrados e grade de quatro atalhos. Celular: navegação inferior com início, dispositivos, limites e projeto; atalhos secundários na tela inicial; grade 2x2. Elementos interativos com foco visível. Respeitar redução de movimento e informar estado por texto, não apenas cor.

## Critérios de aceite técnico
- Não apresentar IP, SSID, usuário, senha, nomes ou dados familiares reais na prévia.
- Nunca simular conexão preenchendo indicadores que pareçam efetivos sem rótulo inequívoco.
- Conservar o fluxo de quota real do Android como etapa independente; comprovar bloqueio e desbloqueio no dispositivo físico, inclusive após desligar a proteção.
- Aplicar esta identidade e o mapa de navegação à interface nativa Kotlin/Compose na próxima etapa, sem alegar que a prévia web é o APK.
- Validar segurança, privacidade, acessibilidade e políticas da loja antes de cobrar ou publicar um produto comercial.

## Finalização visual dos atalhos

Os quatro cards usam pictogramas originais em SVG, com volume, brilho e sombras suaves: radar de dispositivos, roteador, escudo com cadeado e chave, e indicador de rede. Arquivos web/assets/atalho-*.svg, centralizados sobre a paleta vibrante aprovada. Preservar estes recursos no Android e na web.
