# Sprint 7 — Entrada e família escalável (0.9.1-alpha01)

## Entregas
1. Abertura/reentrada e Voltar restauram Início, não a última aba ou modal de configuração. Estado de navegação no ViewModel, não em rememberSaveable. Rotação conserva a aba durante a sessão. PIN correto abre Início.
2. Separado modo responsável protegido de modo supervisionado explicitamente escolhido. Com PIN e modo responsável, abertura mostra entrada e pede PIN uma vez. Modo supervisionado persiste por opção nos Ajustes; criança não vê configurações. Cadeado bloqueia a sessão, não muda o modo escolhido. Controle de VPN preservado.
3. Início local de controle rápido sem contador; contador/limite/tempo extra em Limites ou tela supervisionada. Rotas rápidas para Limites e Rede. A futura tela familiar substitui o painel local após pareamento real; não se apresentam dispositivos remotos simulados.
4. Fundação familiar no backend local: perfis, nome, vínculo já consentido, listagem e resumo por filho sem falsos estados. 3 perfis/4 aparelhos, limites independentes, isolamento e revogação testados. Quota combinada ainda não implementada; [roadmap](FAMILIA_ESCALAVEL.md).

## Evidências
- 108 unitários Android, 33 testes backend, zero falhas. Lint 0 erros (19 avisos e 1 hint). APK e instrumentação compilados.
- [UI/abertura fria](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52504328497) 2 casos instrumentados aprovados e 8 PNGs reais validados em 360x800dp. [Capturas](../design/evidencias/WiFiLimit-091-capturas-reais.png).
- [VPN](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52502697216) + [cota e transição](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52502696932), 1/1 cada. Ambos antes do ajuste final do callback Voltar, sem alteração de serviço/engine/controle.
- [APK 0.9.1-alpha01-dev](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/deab7ca5ee1278e89c89906b104a1151e100ffb7/downloads/WiFiLimit-v0.9.1-alpha01-dev.apk), versionCode 12, 10.560.116 bytes, SHA-256 `04f649bca1b9d30bfea91888c5e64b45eb0f604a0b7144f6ee6c729ed4045fa3`, assinatura original e manifesto conferidos, HTTP 200 e SHA-256 idêntico.
- Nenhuma implantação em banco de produção. Samsung e pareamento físico entre dois aparelhos seguem pendentes.
