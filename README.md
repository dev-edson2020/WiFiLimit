# WiFi Limit

Aplicativo Android comercial em desenvolvimento, independente do Controle dos Pais (ZTE). O limite diário mede uso ativo em qualquer Wi-Fi no aparelho Android supervisionado. Dados móveis ficam fora da cota.

## Estado atual
Sprint 0: estrutura Gradle, Kotlin nativo, tema Material 3 baseado no Stitch, dashboard demonstrativo e domínio puro com testes. **Não ativa VPN nem bloqueia a internet nesta versão.** Não confundir protótipos ou animações com funcionalidades verificadas.

## Organização
- app/: aplicativo e testes.
- design/aprovado/: 21 telas e Design System de referência, sem alterações.
- design/originais/: backups do Stitch, excluídos do Git.
- docs/: requisitos, arquitetura, backlog e testes.
- referencias/: materiais de estudo independentes (não usar código antigo como fonte automática).

## Compilação
Requer JDK 17+, Android SDK Platform 36, build tools 35.0.0 e conexão para baixar dependências. Use o Gradle Wrapper 8.13:
```
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
Windows: `gradlew.bat :app:testDebugUnitTest :app:assembleDebug`. O APK debug usa identificador .debug e não deve ser distribuído comercialmente.

Build inicial aprovado na nuvem: 17 testes, lint sem erros (4 avisos de dependências), APK debug assinado. Veja docs/RELATORIO_SPRINT_0.md.

Leia docs/BACKLOG.md antes de avançar. O próximo gate é a proteção real com liberação verificada no Samsung.

## Painel web

Abra [web/index.html](web/index.html) no navegador para explorar a interface responsiva em temas claro e escuro. Os perfis, os tempos e as ações são dados simulados. O painel ainda não está conectado ao Android.

## Roadmap

- [x] Base Android, arquitetura e design system.
- [x] Testes unitários do domínio e compilação inicial.
- [x] Prévia web responsiva.
- [ ] Medição e bloqueio reais com validação no dispositivo.
- [ ] Pareamento seguro e sincronização com o painel.
