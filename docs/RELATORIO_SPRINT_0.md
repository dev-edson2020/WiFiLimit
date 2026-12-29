# Relatório de entrega — Sprint 0

Data: 28/12/2026 (Brasília)
Versão: 0.1.0-alpha01-dev
Pacote: br.com.edson.wifilimit.debug

## Evidências
- Gradle 8.13, AGP 8.13.2, Kotlin 2.2.10, JDK 17 e SDK 36.
- Executados `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug`: BUILD SUCCESSFUL.
- 17 testes JUnit, 0 falhas, 0 erros.
- Lint: 0 erros, 4 avisos de versões de ferramentas/dependências mais recentes. Versões foram fixadas para reprodução; atualizar deliberadamente depois.
- APK debug com assinatura v2 verificada. SHA-256: `7839f12e49dcb6cbde602cb86da2dd6c44d97822406107119d379bb73d3f3590`.
- Tema claro/escuro e prévia visual do painel, usando cores verificadas no Stitch. Fonte do sistema temporária até importar as fontes e suas licenças.
- Sem permissão de Internet ou VPN, sem coleta de dados e sem bloqueio efetivo na Sprint 0.

## Limitações
Não foi instalado nem executado em aparelho físico ou emulador. O domínio foi testado; o comportamento real da rede ainda depende da Sprint 1. Não é a versão comercial. Nenhuma publicação, compra ou conexão com roteador foi executada.

## Próximo checkpoint
Validar interface do APK debug no Samsung. Em seguida implementar persistência, PIN seguro e adaptador do serviço VPN com garantia de desligamento. Fazer os testes físicos de docs/TESTES.md antes de afirmar funcionamento.
