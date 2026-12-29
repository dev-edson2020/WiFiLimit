# WiFi Limit — regras deste repositório

- Este projeto é independente de Controle dos Pais/ZTE e Limite Wi-Fi 0.1.1. Não editar ou mesclar repositórios antigos.
- Fonte de UI aprovada: design/aprovado/stitch_wifi_limit_android_app_ui/. Não alterar os arquivos exportados; use-os como referência.
- Antes de implementar, leia docs/REQUISITOS.md, docs/ARQUITETURA.md, docs/BACKLOG.md e docs/TESTES.md.
- Trabalhe em uma fatia pequena por vez. Kotlin/Compose nativo, arquitetura simples, lógica de domínio testável.
- Android-only no MVP; cota acumulada de uso ativo em qualquer Wi-Fi, dados móveis fora da cota. Roteador não obrigatório.
- Nunca mostrar estado real que não foi confirmado. Não coletar navegação, não inserir segredos em código, não adicionar serviços sem necessidade.
- Testar cada alteração, registrar limitações. Provar liberação do Wi-Fi no aparelho antes de declarar a proteção pronta.
- Não publicar, comprar, criar serviços pagos ou push remoto sem instrução do proprietário.
