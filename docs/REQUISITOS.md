# WiFi Limit — Termo de abertura e requisitos v0.1

## Problema e objetivo
Pais precisam de um limite diário acumulado de uso da internet por Wi-Fi, sem restringir o aparelho inteiro ou os dados móveis. A regra deve valer no Android supervisionado mesmo fora de casa. O roteador não é dependência do MVP.

## Escopo do MVP
- RF01: definir limite diário em minutos, padrão 120; alterações protegidas por PIN.
- RF02: contar apenas enquanto Android está desbloqueado, tela ativa e rede padrão física Wi-Fi. Não coletar navegação. Contagem é uma aproximação do uso ativo, não medida de cada pacote.
- RF03: preservar consumo ao trocar SSID, desligar Wi-Fi ou reiniciar; dados móveis fora da cota.
- RF04: renovar pela data local à meia-noite; mudanças de relógio devem ser tratadas, sem conceder nova cota ao voltar a data.
- RF05: ao esgotar, bloquear Wi-Fi com mecanismo local autorizado; liberar ao desligar proteção, ao mudar para dados móveis e ao receber tempo extra autorizado.
- RF06: exibir tempo restante, estado real e erros; jamais exibir bloqueado/liberado apenas pela intenção do botão.
- RF07: PIN nunca em texto claro; autenticação e operações sensíveis no aparelho. A VPN permanece visível e pode ser revogada no Android.
- RF08: aviso claro de permissões, política de privacidade e sem servidor/monitoramento de sites na primeira versão.

## Fora do MVP
Conta e sincronização entre aparelhos, painel remoto, perfis múltiplos, integrações de roteador por modelo, agendamento, relatórios, billing, iPhone e publicação. Esses itens fazem parte de hipóteses de produto/roadmap, não promessas disponíveis.

## Produto
Gratuito: regra diária e pausa local básica. PRO: proposta de R$ 19,90 em compra única, sem assinatura. Benefícios comerciais serão definidos após validação técnica e de loja.

## Critérios de aceitação
Ver docs/TESTES.md. Nenhuma publicação ou instalação em aparelhos das crianças antes de validação física do bloqueio, liberação e dados móveis. Sem prometer aprovação na Google Play.
