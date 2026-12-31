# WiFi Limit — preparação comercial (29/12/2026)

Pesquisa de prontidão, não aprovação jurídica ou publicação. Antes de enviar, conferir as políticas vigentes novamente e optar por infraestrutura e orçamento explicitamente autorizados. Nesta etapa nenhuma conta foi criada, nenhum pagamento feito e nenhum projeto remoto de produção foi alterado.

## 1. Produto e diferenciação
- WiFi Limit gratuito e PRO planejado em pagamento único de R$ 19,90. A compra e as funções PRO ainda não existem na alfa; não anunciar venda concluída.
- O diferencial é limitar **Wi-Fi acumulado por uso ativo**, mantendo o aparelho e dados móveis utilizáveis quando não há Wi-Fi. Não prometer controle completo do celular, impedir desinstalação, bloqueio imperceptível ou funcionar em todos os fabricantes sem validação.
- Modo local inicialmente: sem servidor, sem senha do roteador, controle transparente por VPN e PIN. Modo familiar remoto precisa de backend dedicado, consentimento e teste real em dois aparelhos.
- Não reusar logotipo, ativos, textos ou código de outro aplicativo. Refinar o design próprio após validação.

## 2. Play Console — gates
- A documentação informa que registro de desenvolvedor no Play Console tem taxa única de US$ 25. Contas pessoais novas podem precisar de verificação do dispositivo e teste fechado antes de solicitar acesso de produção; a regra consultada exige pelo menos 12 testadores inscritos continuamente por 14 dias para contas pessoais criadas após 13/11/2023. Verificar os requisitos específicos da conta.
- Para novos apps Android móveis, na data da análise a API alvo exigida é 36; o projeto já compila/tem target 36. Reconfirmar em lançamento.
- Gerar AAB de produção, identidade definitiva do pacote sem sufixo debug e chave de upload/produção guardada fora do repositório. Play App Signing, retenção de chave e recuperação devem ser planejadas. O APK atual é de validação, não de venda.
- VpnService: controle parental é uma categoria prevista, mas aceitação depende de revisão de política e do caso de uso. Declarar VPN e finalidade no anúncio/Play Console, demonstrar consentimento e funcionamento perceptível. A alfa usa VPN sem túnel remoto, leitor de pacotes ou transferência; explicar claramente isso no formulário e confirmar a interpretação com a política antes de enviar. Não declarar um servidor VPN inexistente.
- Foreground service: tipo service specialUse atual demanda declaração, justificativa e vídeo do fluxo real para revisão de apps target 34+. Demonstrar notificação visível, início/pausa/stop e motivo técnico.
- Quando houver monitoramento remoto de crianças com dados pessoais transmitidos, revisar política de aplicativos de monitoramento; uso exclusivo parental, notificação e ícone identificável, divulgação e identificador `isMonitoringTool=child_monitoring` quando aplicável. Não projetar monitoramento de cônjuge, terceiros ou ocultação. A alfa local não transmite relatórios.
- Declarar público-alvo/conteúdo com precisão; se crianças forem público do app, aplicar requisitos Families pertinentes. Não inserir publicidade comportamental nem SDK de rastreamento no produto parental.
- Política de privacidade acessível dentro do app e na página da loja, Data Safety coerente com dados realmente coletados. Se o modo remoto criar contas, incluir exclusão de conta dentro e fora do app e exclusão dos dados associados, com fluxo de revogação.

Fontes:
- https://support.google.com/googleplay/android-developer/answer/6112435
- https://support.google.com/googleplay/android-developer/answer/14151465
- https://support.google.com/googleplay/android-developer/answer/11926878
- https://support.google.com/googleplay/android-developer/answer/12564964
- https://support.google.com/googleplay/android-developer/answer/13392821
- https://support.google.com/googleplay/android-developer/answer/12955211
- https://support.google.com/googleplay/android-developer/answer/9888380
- https://support.google.com/googleplay/android-developer/answer/9893335
- https://support.google.com/googleplay/android-developer/answer/10144311
- https://support.google.com/googleplay/android-developer/answer/13327111

## 3. Privacidade e proteção da família brasileira
A LGPD exige avaliar o melhor interesse de crianças/adolescentes; o enunciado ANPD 1/2023 esclarece que as bases legais devem ser avaliadas no caso concreto. Revisar com profissional competente a política, base legal, consentimentos, retenção e direitos antes de enviar dados de menores a um backend.
- Minimizar: apenas limite, tempo diário, estado de controle e identificador pseudônimo quando futuramente vinculado; sem lista de sites, mensagens, localização, MAC, SSID ou microfone.
- Mostrar aviso simples e adequado à idade, autenticação do responsável, consentimento explícito do dispositivo, notificação permanente, revogação e acesso de emergência.
- Não usar conta, banco, logs ou chaves de outros apps para famílias. Estabelecer exclusão/desvinculação e prazo de retenção. Restringir acesso por RLS e auditoria.

Fonte: https://www.gov.br/anpd/pt-br/assuntos/noticias/anpd-divulga-enunciado-sobre-o-tratamento-de-dados-pessoais-de-criancas-e-adolescentes e https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709compilado.htm .

## 4. Compra única e sustentabilidade
- Usar produto digital **não consumível** em Google Play Billing (pilha suportada no momento do lançamento), verificação e confirmação de compra, restaurar acesso em reinstalação, refletir cancelamento/reembolso. Testar com contas de teste e ambiente específico antes de vender.
- Taxa de serviço varia por programa. Exemplo ilustrativo: se elegível e inscrito na faixa de 15%, R$ 19,90 menos 15% = aproximadamente R$ 16,92, antes de impostos, estornos e infraestrutura. Não é previsão de receita.
- A venda única local tem custo marginal menor. Sincronização familiar remota implica hospedagem recorrente: modelar retenção, volume, armazenamento e suporte antes de prometer acesso vitalício ilimitado. **Não mudar unilateralmente a proposta de R$ 19,90.**
- Supabase Free permite dois projetos ativos e há outros projetos no ambiente do responsável; criar um terceiro pode exigir um plano pago ou outra alternativa. Não interromper os apps existentes. Escolher, com aprovação, ambiente dedicado para staging/prod.
- A prévia Vercel Hobby é para uso pessoal/não comercial. Não utilizá-la como serviço monetizado. Selecionar hospedagem comercial e limites de gasto antes de iniciar vendas.

Fontes:
- https://developer.android.com/google/play/billing/lifecycle/one-time
- https://developer.android.com/google/play/billing/deprecation-faq
- https://support.google.com/googleplay/android-developer/answer/112622
- https://supabase.com/docs/guides/platform/billing-on-supabase
- https://vercel.com/pricing

## 5. Próximos gates
1. Finalizar confiabilidade local em Samsung e em outros Android, Wi-Fi/4G/5G, bateria, revogação e recuperação.
2. Antes de comercializar, revisar feedback e acessibilidade; acabamento visual conforme identidade escolhida.
3. Aprovar backend dedicado e custos, implantar em staging com testes de autorização e dois aparelhos reais. Não afirmar que o protótipo já controla outros celulares.
4. Preparar AAB/assinatura, política de privacidade e informações da loja, declaração de VPN/FGS e testes fechados.
5. Integrar compra única em ambiente de testes, restauração da compra, suporte e lançamento somente autorizado.

### Preparação da variante comercial (QA, 31/12)
- [ ] Validar manifesto/DEX do candidato não depurável e sem acesso temporário de laboratório; APK/AAB não assinados, sem distribuição.
- [ ] Aprovar identidade final `br.com.edson.wifilimit`; provisionar armazenamento seguro e backup da chave de upload/assinatura. Registrar apenas certificado público e SHA-1/SHA-256 no OAuth, nunca chave privada. Testes internos e assinatura da Play Store podem exigir fingerprints distintos; não substituir o cliente de laboratório.
- [ ] Testar APK candidato assinado em dispositivos reais voluntários; não ativar regras de menores antes de confirmar liberação, dados móveis e recuperação.
- [ ] Só depois ativar infraestrutura comercial separada e compra/restauração (R$ 19,90, teste PRO opcional de 7 dias, sem mensalidade), documentos e solicitação externa de exclusão. Rever políticas oficiais e orçamento na época da publicação.
