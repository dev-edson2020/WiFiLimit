# Evidências do laboratório virtual

Base 87191f7. Somente demonstrações públicas e convidados descartáveis. Nenhuma conclusão de compatibilidade ou permissão para escrita no aplicativo.

## Como conferir

* O arquivo [catalog.jsonl](catalog.jsonl) contém 107 registros de 57 pares marca/modelo e 93 destinos. Os campos representam a família comercial, o modelo, a revisão, o rótulo de firmware do catálogo, a região indicada explicitamente, o modo e o endereço. null indica ausência de evidência. O país do site não preenche a região. A chave de deduplicação combina os seis primeiros campos. Um F3 da Tenda com os mesmos metadados e outra URL ficou fora da contagem. Várias revisões podem compartilhar uma demonstração. O teste usa a primeira linha do destino, numerada a partir de zero. O resultado vale para a URL, sem extrapolação para todas as revisões.
* Fontes consultadas em 31/12/2026 UTC. [TP-Link Brasil](https://www.tp-link.com/br/support/emulator/) em Residencial → Roteadores → Todos Roteadores Wi-Fi e tabelas por modelo, [Mercusys](https://www.mercusys.com/en/support/simulator/) por modelo, [Tenda](https://www.tendacn.com/simulator) e [Cudy](https://support.cudy.com/emulator/). Quatro catálogos de demonstrações neste recorte. [Brasil](brasil.md) separa o catálogo documental da Claro e as fontes Vivo, TIM, Huawei e Intelbras. A triagem anterior do C6 e das demais marcas está no [README](README.md) e não integra as contagens.
* Em [observations.jsonl](observations.jsonl), checks registra respostas por execução da CI e marcadores visuais por etapa. local traz notas manuais de revisão de execuções Playwright locais. O coletor só permite GET HTTPS no mesmo domínio da demo. Sem preenchimento de senha, gravação ou envio de formulário. As etiquetas são heurísticas de texto. Por exemplo, login pode indicar uma menção a senha e setup pode ser apenas um menu. Sem texto reconhecido, mesmo HTTP 200 fica inconclusivo. Uma transição de controle parental exige marcadores novos de clientes, horários, perfil ou pausa após a navegação, ou inspeção do painel de grupos no RX2 Pro. Um clique sem transição não conta.
* Para reproduzir, executar `node --test tests/virtual/*.test.mjs`. Para ensaio opcional de GUI em ambiente isolado, usar Chrome com sandbox, playwright-core 1.55.1 e `CHROME=$(command -v google-chrome) node tests/virtual/demo.cjs`. Revisar as URLs antes de nova execução. Estão desabilitados downloads de arquivos, áudio, vídeo, fontes, service workers e WebSocket. A [rechecagem](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52882912024) permite imagens do próprio domínio e reconhece campos visíveis de senha. Dois contextos por vez. A CI exige a branch de laboratório, repositório público e marcador [demos] para consultar as demonstrações. Nenhum APK é produzido.
* [Primeira execução de GUI](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52881853374/job/163712251750), [segunda](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52882287805) e [complemento](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52882469126). Avaliar o job demos separadamente das falhas iniciais de transferência e boot.

## Achados

No C20 V5 BR 181213 e no C50 V4 BR 180313 e V6 BR 200730, o menu Controle dos Pais revelou marcadores de clientes e horário. No C20 V4 e C50 V3 apareceram marcadores novos de clientes. Nenhuma gravação foi feita. No C50 V2 o menu ficou visível sem confirmar o conteúdo seguinte. No AX23 V2 foi observado o mapa com clientes, mas a navegação adicional expirou. C64, C80, AX53 e AX72 continuam inconclusivos no coletor restrito a GET. Mesmo HTTP 200 com poucos caracteres ou tela inicial vazia não permite concluir ausência do recurso.

No RX2 Pro apareceu a transição de topologia para grupos com períodos e filtro de URL. N301 e AC8 mostraram o menu sem evidência suficiente de mudança de painel. O AC8 consta como v1.0 no catálogo e aponta para AC8v2Emulator. Não atribuir resultados a uma revisão específica. Os marcadores de entrada dos Cudy e do Mercusys AC12G não demonstram controle. Para comparações AP/Router, a evidência do Archer C6 V4 permanece a observação anterior, fora deste lote. A regressão negativa automatizada de AP usa fixtures.

## Resultados por destino único

| Família | Registros | URLs | GUI legível | Fluxos dentro das GUIs | Inconclusivos | Só catálogo |
|---|---:|---:|---:|---:|---:|---:|
| TP-Link | 36 | 25 | 10 | 5 | 15 | 0 |
| Mercusys | 23 | 20 | 2 | 0 | 18 | 0 |
| Tenda | 24 | 24 | 24 | 1 | 0 | 0 |
| Cudy | 24 | 24 | 24 | 0 | 0 | 0 |
| Total | 107 | 93 | 60 | 6 | 33 | 0 |

| Modelo e revisão do catálogo | Identificação | Modo | Evidência |
|---|---|---|---|
| [AC10 V1](https://www.mercusys.com/simulator/ac10-router/index.html) | 180716(EU)_Router | ROUTER | Inconclusivo |
| [AC10 V1](https://www.mercusys.com/simulator/ac10-ap/index.html) | 180716(EU)_AP | AP | Inconclusivo |
| [AC12G V1](https://www.mercusys.com/simulator/ac12g-eu-v1/web/common/Index.htm) | AC12G(EU)1.0 | — | GUI |
| [AC12G V1](https://www.mercusys.com/simulator/AC12G%28EU%291.0_Emulator/index.html) | 200918(EU) | — | GUI |
| [AC12G V2](https://www.mercusys.com/simulator/emulator_AC12G%28EU%292.0_router/emulator_AC12G%28EU%292.0_router/index.html) | 211203(EU)_Router | ROUTER | Inconclusivo |
| [AC12G V2](https://www.mercusys.com/simulator/emulator_AC12G%28EU%292.0_ap/emulator_AC12G%28EU%292.0_ap/index.html) | 211203(EU)_AP | AP | Inconclusivo |
| [AC12G V3](https://www.mercusys.com/simulator/emulator_AC12G%28EU%293.0_router/emulator_EU_router/index.html) | 211227(EU)_Router | ROUTER | Inconclusivo |
| [MR30G V1](https://www.mercusys.com/simulator/mr30g-eu-ap/index.html) | 180716(EU)_AP | AP | Inconclusivo |
| [MR30G V1](https://www.mercusys.com/simulator/mr30g-eu-router/index.html) | 180716(EU)_Router | ROUTER | Inconclusivo |
| [MR30G V1](https://www.mercusys.com/simulator/mr30g_eu_ap/index.html) | 220315_AP | AP | Inconclusivo |
| [MR30G V1](https://www.mercusys.com/simulator/mr30g_eu_router/) | 220315_ Router | ROUTER | Inconclusivo |
| [MR50G V1](https://www.mercusys.com/simulator/mr50_router/index.html) | 200716(EU)_Router | ROUTER | Inconclusivo |
| [MR50G V1](https://www.mercusys.com/simulator/mr50_ap/index.html) | 200716(EU)_AP | AP | Inconclusivo |
| [MR50G V1](https://www.mercusys.com/simulator/mr50g_eu_ap/) | 220304_AP | AP | Inconclusivo |
| [MR50G V1](https://www.mercusys.com/simulator/mr50g_eu_router/) | 220304_Router | ROUTER | Inconclusivo |
| [MR70X V1](https://www.mercusys.com/simulator/webpages_mr70x/index.html) | 20201103(EU) | — | Inconclusivo |
| [MR70X V2.30](https://www.mercusys.com/simulator/MR70Xv2.3_emulator/development/index.html) | 20260427 | — | Inconclusivo |
| [MR80X V1](https://www.mercusys.com/simulator/MR80X%28EU%291.0&2.0_Emulator/MR80X/index.html) | 220114(EU) | — | Inconclusivo |
| [MR80X V3](https://www.mercusys.com/simulator/mr80xv3-emulator/index.html) | 20230719(EU) | — | Inconclusivo |
| [MR80X V2.30](https://www.mercusys.com/simulator/MR80Xv2.3_emulator/development/index.html) | 20260427 | — | Inconclusivo |
| [V12 ](https://static.tenda.com.cn/doc/2025/05/21/ff660fc35f4441bb9dc64055935bd4af/V12Emulator/index.html) | — | — | GUI · Status do sistema e opções WAN. Advanced sem transição comprovada. |
| [TX2 Pro ](https://static.tenda.com.cn/doc/2025/05/21/449f905e7409408e8f164d132fde0491/TX2ProEmulator/index.html) | — | — | GUI |
| [RX27 Pro ](https://static.tenda.com.cn/doc/2025/05/21/3837ad9b4a3a481c843f7c138ec5984f/RX27ProEmulator/index.html) | — | — | GUI |
| [RX3 ](https://static.tenda.com.cn/doc/2025/05/21/797e8142a70c41dd9229a6952d213404/RX3Emulator/index.html) | — | — | GUI |
| [RX2 Pro ](https://static.tenda.com.cn/doc/2025/05/21/91aca8528f3c4da7bf017ed53f9195b2/RX2ProEmulator/index.html) | — | — | Transição parental · Seis clientes fictícios, Parental Control, grupos, períodos e filtro de URL. |
| [N301 ](https://static.tenda.com.cn/doc/2025/05/21/0e07a041d0cf4d10ab71bda5bdda061b/N301v2Emulator/index.html) | — | — | GUI · Menu parental visível. Sem mudança comprovada após clique. |
| [FH456 ](https://static.tenda.com.cn/doc/2025/05/21/aefc09e81df14374a1eda3fa988513e7/FH456v4Emulator/index.html) | — | — | GUI · Assistente de configuração. |
| [F300 ](https://static.tenda.com.cn/doc/2025/05/21/404d41c0e3eb45a4b535b6ed32228aa1/F300v2Emulator/index.html) | — | — | GUI · Menus de rede e controle parental. Sem segundo estado confirmado. |
| [F6 V3](https://static.tenda.com.cn/doc/2025/05/21/fe1d0216b834477fa942610b662ac392/F6Emulator/index.html) | — | — | GUI · Status e administração de usuários. |
| [F3 ](https://static.tenda.com.cn/doc/2025/05/21/cb5b4dfe23d04540968b4da58fd046ac/F3v3Emulator/index.html) | — | — | GUI · Assistente. Outra entrada F3 sem revisão no catálogo mostrou menu parental e não entrou na contagem. |
| [D301 V2.0](https://static.tenda.com.cn/doc/2025/05/21/6a7a8c7d22524446b314372452b2009d/D301v2Emulator/index.html) | — | — | GUI |
| [AC23 ](https://static.tenda.com.cn/doc/2025/05/21/9324d0d067cf47dd9708a6e55ebac08a/AC23Emulator/index.html) | — | — | GUI |
| [AC21 ](https://static.tenda.com.cn/doc/2025/05/21/f20f6ba958ef45a392258ed0e5a76350/AC21Emulator/index.html) | — | — | GUI · Assistente de configuração. |
| [AC18 ](https://static.tenda.com.cn/doc/2025/05/21/bdc5ff01f82e4e15a36fecc7ec4cb3e9/AC18/index.html) | — | — | GUI · Sem conteúdo legível na primeira tentativa local. A CI posterior reconheceu configuração. |
| [AC10 V1.0](https://static.tenda.com.cn/doc/2025/05/21/8c182a9fd98b4982b1d407e8bc9f4002/AC10v1Emulator/index.html) | — | — | GUI |
| [AC10U ](https://static.tenda.com.cn/doc/2025/05/21/4459773e49c84c518c0e1cc4606e3811/AC10Uv1Emulator/index.html) | — | — | GUI · Sem conteúdo legível na primeira tentativa local. A CI posterior reconheceu configuração. |
| [AC9 ](https://static.tenda.com.cn/doc/2025/05/21/e43cf7474e374572b1d937c7f9e198fa/AC9v3Emulator/index.html) | — | — | GUI · Sem conteúdo legível na primeira tentativa local. A CI posterior reconheceu configuração. |
| [AC8 V1.0](https://static.tenda.com.cn/doc/2025/05/21/80fcc5ff572b4e7da5bb72544ceb114d/AC8v2Emulator/index.html) | — | — | GUI |
| [AC7 ](https://static.tenda.com.cn/doc/2025/05/21/f1c806cf73214639be7bdc3fa3549a39/AC7v1Emulator/index.html) | — | — | GUI · Sem conteúdo legível na primeira tentativa local. A CI posterior reconheceu configuração. |
| [AC5 V1.0](https://static.tenda.com.cn/doc/2025/05/21/d06004e0c0ae4d289bfd5d9b3b1153ed/AC5V1Emulator/index.html) | — | — | GUI |
| [AC19 ](https://static.tenda.com.cn/doc/2025/05/21/b4c56c7f6cce48be9f7324f3074dc44e/AC19Emulator/index.html) | — | — | GUI · Assistente de configuração. |
| [MW5 3-Pack ](https://static.tenda.com.cn/doc/2025/05/21/746f8469a7ae4ad390c4d8fda76b9611/MW5Emulator/index.html) | — | — | GUI · Painel em chinês, estado de rede e conexão. |
| [MX12 3-Pack ](https://static.tenda.com.cn/doc/2025/05/21/72a065ece6794b8d9e24eac90d98505d/MX12Emulator/index.html) | — | — | GUI |
| [MW12 3-Pack ](https://static.tenda.com.cn/doc/2025/05/21/89babdbff8af43f1b00599a9bf6f7f6a/MW12Emulator/index.html) | — | — | GUI |
| [WR11000 ](https://support.cudy.com/emulator/WR11000/) | — | — | GUI |
| [WR6500H ](https://support.cudy.com/emulator/WR6500H/) | — | — | GUI |
| [WR6500 ](https://support.cudy.com/emulator/WR6500/) | — | — | GUI |
| [WR3600E ](https://support.cudy.com/emulator/WR3600E/) | — | — | GUI |
| [WR3600H ](https://support.cudy.com/emulator/WR3600H/) | — | — | GUI |
| [WR3600 ](https://support.cudy.com/emulator/WR3600/) | — | — | GUI |
| [WR3000S ](https://support.cudy.com/emulator/WR3000S/) | — | — | GUI |
| [WR3000E ](https://support.cudy.com/emulator/WR3000E/) | — | — | GUI |
| [WR3000E V2.0](https://support.cudy.com/emulator/WR3000EV2/) | — | — | GUI |
| [WR3000P ](https://support.cudy.com/emulator/WR3000P/) | — | — | GUI |
| [WR3000 ](https://support.cudy.com/emulator/WR3000/) | — | — | GUI |
| [WR3000 V2.0](https://support.cudy.com/emulator/WR3000V2/) | — | — | GUI |
| [WR3000U-256MB ](https://support.cudy.com/emulator/WR3000U-256MB/) | — | — | GUI |
| [X6 ](https://support.cudy.com/emulator/X6/) | — | — | GUI |
| [WR1500 ](https://support.cudy.com/emulator/WR1500/) | — | — | GUI · WR1500 V1.0, firmware 2.3.1-20250328-195333. |
| [WR1300 ](https://support.cudy.com/emulator/WR1300/) | — | — | GUI · WR1300 V2.0, firmware 2.0.4-20240206-090502. |
| [WR1300 V4.0](https://support.cudy.com/emulator/WR1300V4.0/) | — | — | GUI · WR1300 V4.0, firmware 2.3.8-20250124-115930. |
| [WR1300S ](https://support.cudy.com/emulator/WR1300S/) | — | — | GUI |
| [WR1300E V1.0](https://support.cudy.com/emulator/WR1300E/) | — | — | GUI |
| [WR1300E V2.0](https://support.cudy.com/emulator/WR1300EV2/) | — | — | GUI |
| [WR1200E ](https://support.cudy.com/emulator/WR1200E/) | — | — | GUI |
| [WR1200 ](https://support.cudy.com/emulator/WR1200/) | — | — | GUI |
| [WR300S ](https://support.cudy.com/emulator/WR300S/) | — | — | GUI |
| [WR300 ](https://support.cudy.com/emulator/WR300/) | — | — | GUI |
| [Archer AX23 V2](https://emulator.tp-link.com/AX23v2_Emulator/index.html) | 20250814 | — | GUI |
| [Archer AX23 V1](https://emulator.tp-link.com/Emulator_AX23v1/index.html) | 210609 | ROUTER | Inconclusivo |
| [Archer AX53 V1](https://emulator.tp-link.com/Archer_AX53v1_US_simulator_20220222/index.html) | 20220114(US) | — | Inconclusivo |
| [Archer AX53 V1](https://emulator.tp-link.com/Archer_AX53v1_EU_simulator_20220222/index.html) | 20220114(EU) | — | Inconclusivo |
| [Archer AX53 V2](https://emulator.tp-link.com/AX53v2/index.html) | 20240306 | — | Inconclusivo |
| [Archer AX72 V1](https://emulator.tp-link.com/Archer_AX72v1_US_simulator_20220120/index.html) | 210528(US) | — | Inconclusivo |
| [Archer AX72 V1](https://emulator.tp-link.com/Archer_AX72v1_EU_simulator_20220120/index.html) | 210528(EU) | — | Inconclusivo |
| [Archer C20 V5](https://emulator.tp-link.com/c20-v5-br/index.htm) | 181213(BR) | — | Transição parental |
| [Archer C20 V4](https://emulator.tp-link.com/C20V4_EU/index.htm) | 161130(V4) | — | Transição parental |
| [Archer C20 V2](https://emulator.tp-link.com/ArcherC20v2%28UN%29_Emulator/index.html) | 160708 | — | GUI |
| [Archer C20 V1](https://emulator.tp-link.com/Archer%20C20/index.htm) | 140218 | — | GUI |
| [Archer C50 V6](https://emulator.tp-link.com/Archer%20C50%28BR%29%206.0_Emulator/Emulator/index.htm) | 200730(BR) | — | Transição parental |
| [Archer C50 V4](https://emulator.tp-link.com/C50V4_BR_Emulator/Emulator/index.htm) | 180313(BR) | — | Transição parental |
| [Archer C50 V3](https://emulator.tp-link.com/C50V3_EU/index.htm) | 161130 | — | Transição parental |
| [Archer C50 V2](https://emulator.tp-link.com/Archer_C50%28US%29_2.0emulater/index.htm) | 151203 | — | GUI |
| [Archer C50 V1](https://emulator.tp-link.com/Archer_C50_V1/index.htm) | 140218 | — | GUI |
| [Archer C64 V1](https://emulator.tp-link.com/Archer%20C64%201.0-Router-Emulator/index.html) | .221212._Router | ROUTER | Inconclusivo |
| [Archer C64 V1](https://emulator.tp-link.com/Archer%20C64%201.0-AP-Emulator/index.html) | .221212._AP | AP | Inconclusivo |
| [Archer C80 V2](https://emulator.tp-link.com/Archer%20C80%202.20-Router-Emulator/index.html) | 221212.._Router | ROUTER | Inconclusivo |
| [Archer C80 V2](https://emulator.tp-link.com/Archer%20C80%202.20-AP-Emulator/index.html) | 221212.._AP | AP | Inconclusivo |
| [Archer C80 V1](https://emulator.tp-link.com/Archer%20C80%201.0-Router-Emulator/index.html) | 221212_.Router. | ROUTER | Inconclusivo |
| [Archer C80 V1](https://emulator.tp-link.com/Archer%20C80%201.0-AP-Emulator/index.html) | 221212_.AP. | AP | Inconclusivo |
| [Archer C80 V1](https://emulator.tp-link.com/c80_br_router/index.html) | 191011(BR)_Router | ROUTER | Inconclusivo |
| [Archer C80 V1](https://emulator.tp-link.com/c80_br_ap/index.html) | 191011(BR)_AP | AP | Inconclusivo |
| [Archer C80 V1](https://emulator.tp-link.com/c80/index.html#firmware) | 191119(US) | — | Inconclusivo |

## Tráfego de roteador em QEMU

A workflow [.github/workflows/virtual.yml](../../.github/workflows/virtual.yml) executa o teste [openwrt.py](openwrt.py) com Python 3, QEMU 8.2.2 e emulação TCG. Runner padrão Ubuntu 24.04, repositório público, job limitado a sete minutos. Os pacotes são extraídos em diretório temporário sem sudo. [Imagem oficial](https://downloads.openwrt.org/releases/24.10.5/targets/x86/64/) openwrt-24.10.5-x86-64-generic-ext4-combined.img.gz, [SHA-256 publicado](https://downloads.openwrt.org/releases/24.10.5/targets/x86/64/sha256sums) 5b854a7a2909a0b21887ba9be773b0964eb28fef81d6b8399d32a0f270a5d8ff. Transferência por espelho com comparação obrigatória antes de descompactar. A assinatura GPG não foi validada. O gzip retorna aviso de dados após o fluxo comprimido.

Quatro discos temporários com snapshot, 192 MiB por convidado e três pares de sockets anônimos. Nenhuma ponte, TAP, rota de saída ou alteração de filtro no host. As mudanças de serviço e regras são exclusivas dos convidados isolados. Cliente filho em 192.0.2.2, adulto em 203.0.113.2 e origem HTTP em 198.51.100.2 na porta 8080, cada um em sua própria rede de documentação /24. O quarto convidado roteia entre elas. A política é aplicada diretamente no nftables do convidado, independente de qualquer adaptador comercial.

Aceite exige obter o conteúdo esperado por ambos, negar apenas o filho, confirmar o contador da regra e o acesso do adulto, retirar a regra e obter novamente o conteúdo pelos dois. Este teste cobre conexões TCP novas para um destino IPv4. Não valida DNS, IPv6, QUIC, conexões já abertas, Wi-Fi físico, LuCI, sessão do app ou bloqueio geral da internet. Os testes de sessão, recuperação e confirmação de regra são sintéticos.

### Ensaio de roteamento reproduzido por Jarvis — 31/12/2026

O job [52883256473](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52883256473) falhou ao aguardar o prompt de console com hostname específico durante a inicialização. O ensaio local confirmou que o prompt pode ser `root@(none)`. A correção faz a leitura concorrente dos quatro consoles, sincroniza comandos por marcador aleatório ancorado na saída e não pressupõe o hostname.

QEMU 10.0.13 (TCG, pacotes Debian 13 extraídos temporariamente sem instalação no host), imagem OpenWrt 24.10.5 verificada pelo SHA-256 acima, três links por pares de sockets anônimos e discos em snapshot. Resultado local, código de saída 0:

| Etapa | Cliente filho | Cliente adulto |
|---|---|---|
| Antes da regra | HTTP permitido | HTTP permitido |
| Regra de bloqueio seletivo | HTTP negado | HTTP permitido |
| Depois de remover a regra | HTTP permitido | HTTP permitido |

O teste conferiu o contador de pacotes da regra e encerrou os quatro convidados. Nenhum roteador físico ou rede externa foi alterado. O teste demonstra encaminhamento IPv4 seletivo para novas conexões HTTP no firmware OpenWrt virtual; não demonstra integração do aplicativo com o firmware, outros protocolos, compatibilidade de marcas comerciais ou bloqueio de Wi-Fi físico. A [CI 52894414136](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52894414136) repetiu com sucesso o ensaio IPv4.

### Rede IPv4/IPv6 e DNS — ampliação de 31/12/2026

O mesmo laboratório com quatro convidados foi ampliado para tráfego HTTP IPv4 e IPv6, resolução DNS por UDP IPv4 e ICMPv6. Todos os endereços são reservados para documentação e os nomes DNS são fictícios. Não há acesso à internet externa.

| Protocolo | Filho antes | Filho bloqueado | Adulto durante | Filho liberado |
|---|---|---|---|---|
| HTTP/TCP IPv4 | Passou | Negado | Passou | Passou |
| HTTP/TCP IPv6 | Passou | Negado | Passou | Passou |
| DNS/UDP IPv4 | Passou | Negado | Passou | Passou |
| ICMPv6 | Passou | Negado | Passou | Passou |

Cada um dos quatro contadores nftables registrou pacotes descartados (3, 1, 3 e 1 respectivamente). Após retirar as regras, ambos os clientes repetiram os quatro acessos. Execução local com código de saída 0; todos os convidados encerrados. A CI anterior confirma apenas IPv4; a execução ampliada ainda aguarda confirmação independente.

Escopo: um roteador OpenWrt virtual, tráfego para um destino controlado, novas conexões TCP, consulta UDP DNS e eco ICMPv6. Não prova filtragem geral da internet, DNS sobre HTTPS, QUIC, VPN, conexões existentes, Wi-Fi físico, nem integração ou compatibilidade com os firmwares dos fabricantes.

A CI [52895249742](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52895249742) falhou antes de produzir tráfego IPv6 porque a interface do convidado virtual permaneceu com IPv6 desabilitado após parar netifd (RTNETLINK permission denied). A preparação foi ajustada para habilitar IPv6 explicitamente nos quatro kernels convidados, não no host. A execução local repetiu os quatro protocolos, os contadores e a liberação com código de saída zero. A nova CI deverá confirmar essa correção.
