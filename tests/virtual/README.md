# Laboratório de roteadores


Consulte a [rodada posterior de demonstrações e OpenWrt](RESULTADOS.md). As limitações abaixo referem-se ao primeiro ensaio local.
## Reprodução e aceitação

Na raiz do projeto, com Node 22 ou posterior, executar `node --test tests/virtual/*.test.mjs`. Nenhuma dependência externa. Cada execução começa com estado vazio e abre apenas portas efêmeras em 127.0.0.1. O cliente de teste escolhe um canal por porta. Isso isola cenários, sem autenticar dispositivos. O intermediário toma a decisão por canal e ignora cabeçalhos de identidade. O destino HTTP registra só o contador em memória.

1. O filho chega ao destino. Negar alteração contra o adulto. Pausar o filho e recusar revisão antiga.
2. Filho e desconhecido recebem 403, mesmo declarando ser adulto. O adulto obtém a segunda entrega.
3. Liberar o filho produz a terceira entrega. Remover a configuração fecha o canal. Derrubar o destino produz 503.
4. Os perfis de interface sintéticos exigem evidência separada por modo, revisão e firmware. Nenhum perfil habilita escrita.

Tráfego HTTP local real com política simulada na aplicação. Não prova filtragem IP, DNS, IPv6, QUIC, VPN, roteamento ou comportamento de hardware. O ambiente não possui /dev/kvm, qemu-system-x86_64, Docker ou Podman. O KVM da CI Android não faz parte da rede de testes. Sem imagem instalada. Próxima etapa recomendada em host isolado autorizado com [OpenWrt x86](https://openwrt.org/docs/guide-user/installation/openwrt_x86) e QEMU. Verificar assinatura e hash da imagem oficial, discos temporários e duas redes internas sem ponte, NAT externo ou encaminhamento ao host. Dois convidados LAN e um destino WAN local. Repetir a sequência acima com contadores de firewall, conexões novas e existentes, IPv4 e IPv6, hora civil, reinicialização e restauração do snapshot. GNS3 adiciona dependências de virtualização. CHR fica fora até revisão da licença e da necessidade.

## Fontes e níveis de evidência

Somente o modelo e a revisão observados contam. Região do site não garante firmware regional. Versões ausentes permanecem desconhecidas. Nas duas demos do C6 V4 comparei os menus, sem gravar. As demais aberturas estão identificadas segundo o levantamento anterior. Catálogo não prova controle.

| Grupo | Evidência | Limite |
|---|---|---|
| [TP-Link BR](https://www.tp-link.com/br/support/emulator/) | Archer C6 V4 [Router](https://emulator.tp-link.com/Archer%20C6%204.0-Router-Emulator/index.html) apresenta Advanced → Parental Controls, perfil de duas horas pausado. Levantamento anterior identificou 221212, dias úteis, fim de semana e descanso. [AP](https://emulator.tp-link.com/Archer%20C6%204.0-AP-Emulator/index.html) apresenta Network Map, Internet, Wireless e System | Não transferir a capacidade para AP. C20, C50, C64, C80, AX23, AX53, AX72 e EX3000 são candidatos |
| [Mercusys global](https://www.mercusys.com/en/support/simulator/) | MR70X V1 1.0.1 Build 20201103 Rel.60187(4555) e V2.30 listada 20260427 chegaram ao login na triagem | Sem login. AC10, AC12G, MR30G, MR50G, MR60X, MR80X e Halo em catálogo |
| [Tenda](https://www.tendacn.com/simulator) | Assistentes AC10 V1 e RX3 na triagem | AC8 com revisão divergente. AC23, RX2 Pro, TX2 Pro, N301, MW5 e V12 candidatos |
| [Cudy](https://support.cudy.com/emulator/) | WR3000 V1.0 2.4.5-20250520-124102 com português na triagem | Login sem prosseguir |
| [ASUS](https://demoui.asus.com/ParentalControl.asp) | ZenWiFi XT8/RT-AX95Q | Erro de protocolo na triagem |
| [D-Link RU](https://anweb.dlink.ru/) | DIR-842/R1, DIR-300/A/D e DSL-2740U/RA/V2 | Catálogo regional |
| [Netis](https://www.netis-systems.com/products/NC21.html) e [DrayTek](https://draytek.com/support/resources/?type=live+demo) | NC21 e Vigor C410 | Catálogo |
| [Huawei BR](https://consumer.huawei.com/br/support/content/pt-br15806328/) | AX2S, AX2, AX3, AX3 Pro, WS318n, Mesh 3/7, Q2 Pro. Documentação de horários e sites | Não inferir cota diária nem firmware de operadora |
| [Intelbras BR](https://manual-bifrost.intelbras.com.br/ChangeLogW5_1200F.html) | Wi-Force W5-1200F, [guia](https://manual-bifrost.intelbras.com.br/guias/Guia_W5_1200F_01-26_site.pdf) | Distinguir repetidor e roteador. Sem capacidade inferida |
| [Vivo BR](https://vivo.com.br/para-voce/produtos-e-servicos/para-casa/internet/vivo-smart-wi-fi) | Smart Wi-Fi | Identificar a ONT, firmware da operadora, privilégios, gateway e papel do repetidor antes de qualquer integração |
| ZTE | F670L V9.0.11P3N10. Evidência anterior de leitura e criação desativada com janela comum seguida de remoção | Sem novo acesso. Sempre, virada da noite e efeito real exigem prova autorizada separada |

Priorizar no Brasil gateway da operadora, Archer antigo identificado pela etiqueta, Huawei e Intelbras. Sem credencial de demonstração explícita, parar na entrada. Para validar hardware, exigir autorização específica, inventário antes e depois, cliente descartável, acesso de recuperação independente, restauração e conferência das regras originais.
