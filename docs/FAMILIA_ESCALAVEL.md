# WiFi Limit — família com vários filhos

## Produto comercial
Uma instalação no Android de cada criança efetua a proteção local. O mesmo aplicativo em modo responsável gerencia **vários perfis** e seus aparelhos vinculados, via autenticação e backend dedicado. A tela inicial do responsável não é o editor de limites; será uma lista de filhos, estado confirmado e atalhos individuais. O modo supervisionado só é escolhido explicitamente e mostra o contador do aparelho. Em 0.9.1, a tela inicial é o painel de controle local real; nenhum perfil remoto ou status fictício é apresentado.

## Modelo de dados e regras
- Responsável/família: identidade autenticada e autorização escopada.
- Perfil de filho: UUID e nome de exibição. Não exigir dados sensíveis nem idade exata para cadastrar um perfil; consentimento e privacidade precisam ser definidos antes da produção.
- Aparelho: vínculo consentido e revogável entre identidade do aparelho, responsável e perfil; cada telefone possui estado de rede, consumo, revisão de política e última confirmação próprios.
- Uma família pode ter três, quatro ou mais filhos; um perfil pode ter mais de um aparelho. A lista cresce sob demanda (rolagem apenas quando necessária).
- Política: fase inicial de quota por aparelho, aplicada offline pelo monitor local. Possível modo de quota compartilhada por filho exige sincronização, alocação consistente do orçamento, tratamento de offline e concorrência. Não anunciar limite compartilhado como pronto sem prova em dois aparelhos.
- Ações por filho: enviar pausa/limite aos aparelhos vinculados e exibir separado **enviado**, **confirmado**, **offline** ou **erro**. Nunca indicar bloqueio só pela intenção do botão. Ações globais não alteram aparelhos fora da família.
- Dados móveis fora do limite; nenhuma navegação, localização, conteúdo ou credencial de roteador coletados. Android MVP; iPhone/Windows são integrações separadas.

## Evolução recomendada
1. Estabilizar entrada no Início, separar modo responsável e supervisionado, preservar PIN e validar VPN local (0.9.1).
2. **Contrato de perfis concluído localmente:** criação, edição, associação de aparelho consentido a perfil, listagem por responsável e resumo sem falsos estados. 33 testes do backend, incluindo três filhos/quatro aparelhos, isolamento familiar e revogação. O próximo incremento prepara cliente Android, agrupamento de relatórios e armazenamento atômico de revisão e sequência; sem iniciar rede, VPN ou controle remoto nesta alfa.
3. Provisionar ambiente dedicado **aprovado**, autenticação e pareamento em dois aparelhos; nenhum uso dos bancos existentes de outros aplicativos nem custos sem autorização.
4. Implementar painel de lista familiar, estados reais e ações individuais; adicionar prova de três perfis, múltiplos dispositivos por perfil e desconexão/reconexão.
5. Somente depois, quota compartilhada entre aparelhos se escolhida e viável; política de loja, testes fechados e compra única PRO planejada.

## Propostas
[Painel familiar](../design/propostas/familia/alternativas.html): cards, lista compacta e grade de perfis. Recomendação: lista compacta. Dados exclusivamente ilustrativos, recurso remoto em desenvolvimento.
[Início local](../design/propostas/familia/inicio-local.html): painel de atalhos, controle rápido e menu simples. Recomendação: controle rápido, deixando o contador em Limites.
