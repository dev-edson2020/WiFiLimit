# Matriz de compatibilidade — WiFi Limit (QA)
 
Atualização: 01/01/2027. Compatibilidade é por modelo + revisão de hardware + versão de firmware + modo de operação, nunca apenas pela marca. As colunas são independentes. “Não comprovado” não significa que o roteador seja incapaz; significa que o aplicativo ainda não demonstrou a operação.

| Modelo / revisão | Firmware / modo | Inventário Wi-Fi | Inventário por cabo | Bloquear e liberar pelo roteador | Horários / dias | Cota diária |
|---|---|---|---|---|---|---|
| ZTE F670L | V9.0.11P3N10 / roteador doméstico | Leitura física no fluxo anterior | Não comprovado integralmente | Usuário confirmou bloqueio no fluxo anterior; repetir no candidato atual | Leitura e ensaio de criação desativada; efeito real pendente | Não comprovado pelo roteador |
| TP-Link TL-WR840N v6 BR 00000006 | 0.9.1 3.16 v004c.0 Build 171225 Rel.78450n / roteador | 2/2 estações, contagem e registros conciliados; aparelho real | DHCP mostra concessões, não inventário Ethernet completo | Estado físico do filtro observado: desligado / Deny / 0 entradas; operações em fixture, sem efeito real comprovado | Não comprovado | Não comprovado |
| TP-Link Archer C6 V4 | Demo Router (rótulo 221212 na triagem) | Menu de clientes demonstrado | Não comprovado | Menu/pausa em demonstração, sem efeito físico | Menu de períodos em demonstração | Limite de perfil visto na demo, efeito não comprovado |
| TP-Link Archer C6 V4 | Demo AP | Mapa de rede em demonstração | Não comprovado | Não promover capacidade de Router para AP | Não comprovado | Não comprovado |
| TP-Link Archer C20 V5 | BR 181213 / demo | Interface de clientes observada; tipo de conexão não conciliado | Não comprovado | Não comprovado | Interface observada | Não comprovado |
| TP-Link Archer C50 V4 / V6 | BR 180313 / 200730, demos distintas | Interfaces observadas; tipo de conexão não conciliado | Não comprovado | Não comprovado | Interface observada | Não comprovado |
| Tenda RX2 Pro | Revisão/firmware a identificar / demo | 6 clientes fictícios no menu parental | Não comprovado | Não comprovado | Períodos observados na demo | Não comprovado |
| Huawei AX2S / AX3 | Firmware a identificar / documentação | Pendente | Pendente | Pendente | Documentado por fabricante | Não comprovado |
| Intelbras W5-1200F / RF1200 | Firmware a identificar / documentação | Pendente | Pendente | Pendente | Pendente | Pendente |
| Huawei HG8245Q2 / Sagemcom F@st 3486 / ZTE F6645 | Firmware/operadora a identificar / guias de operadoras | Guias de consulta, não testados | Pendente | Pendente | Pendente | Pendente |

**Família (Android vinculado):** alternativa independente da marca do roteador para os aparelhos Android supervisionados; sem alegar controle de TVs, PCs ou iPhones por esse modo. O Android e o servidor têm seus próprios testes, não confundidos com certificação de roteador.

## Critério de aceitação

1. Identificação exata e sessão autorizada. O painel original nunca é exibido na navegação comercial.
2. Separar uma concessão DHCP de uma estação Wi-Fi realmente associada e de uma presença Ethernet. Comparar inventário nativo contra contagem independente, incluindo um dispositivo desconhecido de teste.
3. Para gravar, testar exclusivamente rede isolada com administrador independente, recuperação, estado original guardado, alvo descartável identificado e aparelho testemunha. Não modificar filtros globais pelo toggle individual. Um toggle só é liberado quando o modelo/firmware/modo e a capacidade estão demonstrados.
4. Bloquear o alvo, verificar tráfego IPv4 e IPv6 sem dados móveis, manter testemunha conectada, liberar o alvo e confirmar o estado original. Se houver perda de resposta, reler antes de qualquer tentativa.
5. Horários e dias exigem testes próprios incluindo virada de meia-noite. Cota diária exige medição de uso acumulado, reinício e persistência. Não traduzir simplesmente a presença de um menu em funcionalidade.
6. Roteador não compatível: tela nativa de consulta quando comprovada, explicação curta e acesso direto a Família. Não abrir a interface original nem oferecer um toggle sem integração.

## Sequência de expansão
Primeiro finalizar o candidato atual na rede doméstica ZTE e, em bancada isolada, o firmware TL-WR840N conhecido. Depois priorizar C6/C20/C50 se o equipamento físico estiver disponível, seguido pela ONT da Vivo, Huawei, Intelbras e um modelo da Claro. Identificar os aparelhos antes de comprar ou reproduzir o trabalho. Cada aprovação é por operação, não por marca.

Fontes e evidências: [registro técnico TP-Link](TP_LINK_SELECTIVE_ACL.md), [laboratório virtual](../tests/virtual/RESULTADOS.md), [triagem Brasil](../tests/virtual/brasil.md), [leitura e toggle isolado no Android](https://github.com/dev-edson2020/WiFiLimit/actions/runs/53201428229), [documento oficial TL-WR840N V6](https://static.tp-link.com/2017/201712/20171222/1910012303_TL-WR840N_V6_UG.pdf).
