# TP-Link TL-WR840N(BR) V6 — diagnóstico de compatibilidade

Status: candidato de laboratório, sem certificação em hardware e sem escrita nativa.

## Evidência

- 01/01/2027: etiqueta do aparelho do setor de radiologia confirma TL-WR840N(BR), versão de hardware 6.0. Firmware físico posteriormente confirmado após login autorizado. Nenhuma credencial, identificador do aparelho ou dado da rede foi copiado para o repositório.
- O [emulador oficial deste modelo](https://emulator.tp-link.com/Emulator_TL-WR840NV6%28BR%29/index.htm), indicado na [página brasileira de suporte V6](https://www.tp-link.com/br/support/download/tl-wr840n/v6/), abriu e exibiu o firmware 0.9.1 3.16 v0001.0 Build 171220 Rel.74012n, hardware TL-WR840N v6 00000006, modo Roteador.
- Telas conferidas no emulador:
  - DHCP → Lista de Clientes: nome, MAC, IP e tempo de concessão; a lista de DHCP não certifica que o dispositivo está online.
  - Wireless → Estatísticas: MAC, estado Associado, pacotes e SSID; sem IP. Juntar as duas fontes pelo MAC inequívoco.
  - Controle dos Pais: até quatro MACs, uma agenda compartilhada, intervalo de 30 minutos, lista de URLs autorizadas. Não equivale ao limite diário cumulativo da Família.
  - Controle de Acesso: configuração global com regra padrão permitir ou negar, regras individuais (Host LAN, alvo, horário, regra, estado, direção e protocolo). Na criação existem opções de qualquer host/horário, negar/permitir e protocolos. Não aplicar nenhuma política global automaticamente.
- Nenhuma configuração real ou simulada foi gravada nesta inspeção. O emulador não demonstra que o tráfego de um aparelho foi efetivamente bloqueado.

## Código de laboratório

`tests/router/tplink_wr840n_v6_reader.cjs` implementa a normalização e fusão das duas tabelas observadas, verificando modelo/firmware/modo e colunas. Trata consultas incompletas, endereço desconhecido e conflitos de identidade sem inventar estados. A leitura de ACL nunca habilita escrita. Não está conectado ao Android ou à rede real.

Teste: `node --test tests/router/tplink_wr840n_v6_reader.test.cjs` — 9 casos aprovados localmente.

## Próximos gates

1. Firmware físico e modo Roteador confirmados na unidade de propriedade do usuário. Não confundir com a rede institucional.
2. Implementar navegação de leitura por origem local, sessão explícita e campos verificados; testar páginas vazias, sessão expirada e mudanças de rede.
3. Em laboratório isolado, provar bloqueio apenas de um aparelho e restauração, sem mudar política global, verificar IPv4/IPv6, rede de convidados, Ethernet e horários; validar firmware físico antes de declarar suporte.
4. A interface comercial deve mostrar somente capacidades confirmadas, e manter a modalidade Família quando o roteador for incompatível.

## Estrutura do login (somente leitura)

Na mesma data, a página de entrada já aberta no Chrome local mostrou o rótulo exato TL-WR840N, dois inputs visíveis e botão Login representado por um elemento `label` com um `span`, não um botão HTML padrão. O iframe informativo de QR do fabricante explica por que a sondagem genérica ZTE não aceita automaticamente aquele formulário. A leitura foi restrita aos elementos e atributos públicos, sem ler/preencher valores, executar tratamento de login ou consultar o painel autenticado.

`tests/router/tplink_wr840n_v6_login.cjs` reconhece a estrutura observada e rejeita origens divergentes, campos extras, desafios e iframes desconhecidos. O retorno é apenas **candidato**; nunca habilita login nativo. Os 7 testes usam HTML sintético e não fazem requisições ao aparelho. Validar a sessão e a ação original em bancada autorizada antes de integrar o formulário nativo.

## Confirmação física de 01/01/2027

- Login pelo painel do equipamento pessoal autorizado: confirmado.
- Hardware: `TL-WR840N v6 00000006`; firmware `0.9.1 3.16 v004c.0 Build 171225 Rel.78450n`; modo Roteador. É diferente do firmware do emulador.
- DHCP: tabela com as cinco colunas esperadas e duas concessões. Controle dos Pais e Controle de Acesso presentes; ambos desativados; política padrão de permitir no Controle de Acesso. Nenhuma configuração gravada, nenhuma informação identificável de cliente publicada.
- Adicionada variante de leitura de DHCP e ACL: dez testes aprovados localmente. Associação sem fio física e operações de escrita ainda precisam de prova independente; não confundir DHCP com presença online ou compatibilidade certificada.
