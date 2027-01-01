# Comparação de firmware oficial TP-Link (somente leitura)

01/01/2027. Arquivos originais baixados das páginas oficiais [Archer C20 V5 BR](https://www.tp-link.com/br/support/download/archer-c20/v5/) e [Archer C50 V4 BR](https://www.tp-link.com/br/support/download/archer-c50/v4/). Comparação de arquivos do sistema de arquivos interno, sem instalar, executar ou atualizar firmware. O nome do arquivo original pode conter marcadores UN/EU mesmo no catálogo brasileiro; portanto o modelo deve ser confirmado novamente no hardware. A análise se limita ao frontend estático.

| Pacote | SHA-256 do ZIP | SHA-256 da imagem |
|---|---|---|
| C20 BR V5 181213 | `fbdb174d1227b0789e4173826befe5f17dc4eb1172faece50d527ed2264d0a5b` | `854a2ebef855bce2638fe54378574916536510886e11883f6d80ea9f8d32c6ef` |
| C20 BR V5 241231 | `5460d28a016b8bb0e89e9abef6108d296efb96580c1f2c0acf25c823af90eff8` | `46740eba05dfa74756d138946b39a9f9c3a308f84c475c3a71d3e76756f9f556` |
| C50 BR V4 180313 | `e1da16b008af6417bd3da1799078578b023050495fda89153dbfb72194b2b539` | `db2bd69d36a23786bf74954f55f955189764e1cd2c94a304f0e706cf93d48d90` |

## Constatações

* Ambas as versões C20 V5 e a imagem C50 V4 contêm tabelas de estações e de filtragem separadas para 2,4 GHz e 5 GHz. As rotas separadas são parte da compatibilidade, não se pode mostrar somente a primeira banda como inventário completo.
* O editor `wlAclAdv.htm` para 2,4 GHz das duas versões do C20 tem o mesmo SHA-256 (17999d7c3763f0da53577ed82e1967c8e18b13c7fb98804815c170087f0a4809) que o firmware TL-WR840N BR V6 171225 previamente revisado. Os dois C20 compartilham também o editor 5 GHz (86d93cfb981b52a8fd299d6c25e091e6ec8afcfcd7165c7edeb0c3c9b6811e0b). **A identidade da página por hash não prova a mesma topologia, autenticação ou comportamento.**
* O emulador público anunciado para C20 BR V5 181213 usa páginas estáticas diferentes do binário C20 BR 181213. Os dois editores do emulador C20 têm hashes idênticos aos do binário C50 V4 180313 (0fba020b1424c53ed36b133e7913071829c251ade382db84a3ffd17fbc373555 e b19dae430c2d6e51ff066f16e6b0f5b5d3b444a1fb4400a8ad316402aa18870d); a página DHCP também coincide (16894d9f3e23fc9448651c4896ecddfb00d73f980ea5d80ee00fe9f61a279865). Não usar o emulador como prova de identidade do produto.
* Entre as versões do C20, a interface do editor permaneceu idêntica, mas status, DHCP, estatísticas e lista de filtro mudaram. A página oficial ainda registra mudança de modo de login em 200526 e correções de segurança posteriores. A atualização de revisão pode invalidar a integração existente.

## Caminho para integração

Reutilizar a reconciliação sem rede de `multi-radio-inventory.js`, não o adaptador específico de uma única banda. Para cada perfil futuro, verificar primeiro modelo e firmware exibido, modo, lista independente de rádios e identidade de cada interface, depois contagens por rádio e a lista nativa. Se a página mudar carregando outro modo ou versão, cancelar a consulta. Não promover `WLAN_FILTER_WRITE` ou qualquer outra capacidade até o correspondente teste autorizado no dispositivo real. Nenhum firmware foi instalado e não há comprovação de bloqueio físico para as três imagens analisadas.
