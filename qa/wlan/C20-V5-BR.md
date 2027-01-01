# Archer C20 V5 BR — triagem de interface (01/01/2027)

Fonte: [emulador oficial C20 V5 BR 181213](https://emulator.tp-link.com/c20-v5-br/index.htm), catálogo brasileiro do fabricante. Consulta HTTP GET apenas aos arquivos estáticos. Não houve autenticação, gravação ou teste de tráfego. O rótulo do catálogo não certifica o firmware de um aparelho físico.

Os arquivos servidos mostram que o mesmo modelo tem rotas diferentes para 2,4 GHz e 5 GHz. O menu distingue Router, Hotspot, AP, Client, Repeater e MSSID. O leitor do TL-WR840N não deve ser reaproveitado como se fosse universal: a lista 2,4 GHz usa o índice zero; a lista de 5 GHz usa índice um. Os editores escolhem pela banda. O nome SSID pode coincidir entre rádios e não comprova o escopo da regra.

| Arquivo do emulador | SHA-256 | Evidência |
|---|---|---|
| `main/status.htm` | `05b2eeb1b8f5373c9dea85c462cf76c78aedaca5dfc553bed97e22acb8b53e85` | versão de hardware/firmware, modo e indicadores de rádios |
| `main/dhcpClient.htm` | `16894d9f3e23fc9448651c4896ecddfb00d73f980ea5d80ee00fe9f61a279865` | tabela de concessões, não presença por cabo |
| `main/wlStats.htm` | `fef60893bc1fb7a0c4a7f1d0c13bc0f3419e829e342e1d6b7126badc43f96caa` | estações 2,4 GHz e contagem |
| `main/wlStats5G.htm` | `cd18ac31c9687ed226091f577a3321afb720260db9f31ff251e67f967c5801e0` | estações 5 GHz e contagem separada |
| `main/wlAcl.htm` | `c7a782fd352c5a3ddaef870438cba074b08a8034f6500be2875b3e856ebf763b` | filtro identificado na interface de 2,4 GHz |
| `main/wlAcl5G.htm` | `d596d7928c051319c63d2e9a985fcad2b13a895c679f1f4f5016998fecb9fb24` | filtro identificado na interface de 5 GHz |
| `main/wlAclAdv.htm` | `0fba020b1424c53ed36b133e7913071829c251ade382db84a3ffd17fbc373555` | editor seleciona 2,4 GHz |
| `main/wlAclAdv5G.htm` | `b19dae430c2d6e51ff066f16e6b0f5b5d3b444a1fb4400a8ad316402aa18870d` | editor seleciona 5 GHz |

`multi-radio-inventory.js` é um contrato de QA independente do fabricante: exige identidade dos rádios, consulta da mesma rodada, total de estações por rádio, validação de linhas, e evita dupla contagem em situação de roaming. Não atribui Ethernet a uma concessão DHCP. Se não houver contagem independente de cada rádio, o inventário completo não é comprovado. A validação do contrato não habilita comando físico nem registra perfil comercial. O passo seguinte é confirmar identidade e formatos do painel em hardware de teste autorizado e então conectar o leitor nativo somente à capacidade comprovada.

Teste local: `node --test tests/router/multi_radio_inventory.test.cjs` (sem rede e sem dependências externas).
