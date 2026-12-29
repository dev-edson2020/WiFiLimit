# Sprint 6 — Pure Neon (0.9.0-alpha01)

Edson aprovou os dois temas em 29/12/2026. Identidade azul/ciano da família de aplicativos, agora mais limpa.

1. Design System: paletas claro/escuro, ícones lineares, gradiente, estados positivos/negativos com texto. [Referência aprovada](../design/aprovado/pure-neon/DESIGN_SYSTEM.md).
2. Início e Limites: aro responsivo, switches de controle/pausa/agenda, ações essenciais. A VPN começa somente após consentimento e o estado visual reflete o monitor.
3. Rede, Ajustes e supervisionado: detalhes técnicos, histórico e ajuda/privacidade sob demanda, ferramentas de teste em Ajustes (debug), PIN por sessão preservado. PRO segue em planejamento.

## Validação
- 95 testes unitários, compilação APK/testes e lint sem erros (14 avisos e 1 hint).
- [UI/PIN](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52498021191) relatório instrumentado 1/1, nenhum erro/falha/skip, em 360x800dp; exportação posterior das imagens falhou e foi removida do pipeline. Não houve inspeção externa das capturas nativas.
- [VPN](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52496973561) pausa, liberação, reaplicação e parada 1/1 sem falhas. Removida mensagem sobreposta aos toggles após regressão; feedback de erro permanece inline.
- [Cota e transição](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52496973532) 1/1 sem falhas após retry de dependências HTTP 429.
- [APK 0.9.0-alpha01-dev](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/b7ebc2de40eae5d7c578de57936337f17feaa2cc/downloads/WiFiLimit-v0.9.0-alpha01-dev.apk), versionCode 11, 10.359.387 bytes, SHA-256 `66e7afeb3be3f4e73d44bf2f73c07d35f29d940d40728fdc640c035cf01afe6a`, assinatura original e manifesto mínimo conferidos.
- Validar no Samsung: atualizar por cima, PIN único, tema, toggles, cota de 1 minuto (Ajustes → Ferramentas de teste), pausa/liberação. Emergência: Android → VPN. Backend continua local, sem serviço ou pagamento novo.
