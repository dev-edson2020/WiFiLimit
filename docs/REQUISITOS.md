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

## Escopo comercial Android — decisão de 29/12/2026
Um único APK Android, dois modos de uso claramente distintos no primeiro acesso:

- **Controlar Wi-Fi de casa (roteador):** o responsável instala o aplicativo apenas em seu próprio Android. Configura o acesso autorizado ao roteador compatível, consulta os dispositivos/regras e pode pausar/liberar o acesso na rede doméstica; não precisa instalar o app nos outros aparelhos. Não promete controle cumulativo, redes externas ou suporte universal. Compatibilidade deve ser verificada por modelo e firmware; integrar primeiro o ZTE F670L já estudado em projeto separado, sem incorporar credenciais ou fazer alterações não autorizadas.
- **Supervisionar em qualquer Wi-Fi (família):** um único APK Android, com papéis responsável e supervisionado. Pareamento por convite, consentimento visível e permissão Android no aparelho supervisionado. Limites de uso ativo acumulado e pausa por perfil/aparelho, dados móveis livres. O servidor transmite regras e confirmações; aplicar a última regra local válida sem depender continuamente do servidor. Exibir atrasos e falhas honestamente, nunca anunciar bloqueio antes da confirmação.
- A tela inicial oferece as duas modalidades com textos curtos e linguagem simples. Configuração do roteador e vínculo familiar são independentes; o usuário pode usar ambas. Suporte Android apenas; iOS não faz parte do produto planejado.
- Esta é a direção planejada; o laboratório familiar foi validado em um Samsung, mas o fluxo comercial, a integração de roteadores no WiFi Limit e a validação completa ainda não estão prontos.

## Fora do MVP original e gates comerciais
Conta permanente, integração comercial de roteadores, múltiplos dispositivos reais, relatórios, billing e publicação exigem validação própria. iOS fora do escopo.

## Produto
Gratuito: regra diária e pausa local básica. PRO: proposta de R$ 19,90 em compra única, sem assinatura. Benefícios comerciais serão definidos após validação técnica e de loja.

**Posicionamento:** escolha o jeito mais simples de cuidar do Wi-Fi da família. Demonstração curta dos dois modos, página na Google Play com capturas reais e compatibilidade explícita, tutorial de instalação em poucos passos e teste fechado com famílias voluntárias. Não anunciar funcionalidades ainda não implementadas, compatibilidade universal ou proteção impossível de desativar.

## Critérios de aceitação
Ver docs/TESTES.md. Nenhuma publicação ou instalação em aparelhos das crianças antes de validação física do bloqueio, liberação e dados móveis. Sem prometer aprovação na Google Play.
