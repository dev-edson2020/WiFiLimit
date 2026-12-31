# QA: identificação e capacidades de roteador

**Endereço detectado não significa compatibilidade.** O Android usa apenas a
rota IPv4 privada do Wi-Fi ativo (não faz varredura de rede). O único
adaptador de escrita em laboratório continua o ZTE F670L com firmware
V9.0.11P3N10, na origem local HTTP exata. Outros modelos continuam com
painel original explícito ou modo familiar Android.

Após login, a leitura e a criação têm a mesma regra de identidade: exatamente
um rodapé, tokens de modelo e versão exatos, sem sufixos/prefixos, nomes
conflitantes ou caracteres parecidos. Um painel parcial sem marcador único
de sessão não prova login e não pode apresentar regras como confirmadas ou
salvar credenciais. Uma incompatibilidade explícita invalida a lista antiga
e a autorização de reutilização de cookies, sem apagar senhas salvas.

### Capacidades verificadas no laboratório
- ZTE identificado: leitura de regra, consulta WLAN/LAN quando suportada,
  toggle de regra Internet e criação **desativada** por MAC com horário
  de um mesmo dia, somente nos controles reconhecidos e releitura.
  Filtro de sites, parâmetros ambíguos e regras sem identidade permanecem
  somente leitura. Alterar horário de regra existente ainda é rascunho
  local explicitamente sem gravação; o painel original continua disponível.
- Outros 4 fabricantes (93 URLs de demos) têm evidência de interface somente:
  não autoriza escrita, compatibilidade física, detecção de modelo real
  nem agendamento universal. Ver relatório em tests/virtual/RESULTADOS.md.
- Limite cumulativo em qualquer Wi-Fi pertence ao modo Android supervisionado,
  não é prometido pelo firmware do roteador.

47 testes locais do DOM sintético aprovados: rejeição de modelo/firmware
parecidos, conflito, rodapé/marker duplicado e ações com identidade
incompatível. Enviar a mesma regressão e o WebView Android real ao CI.
Nenhum roteador físico ou credencial consultados nesta rodada.
