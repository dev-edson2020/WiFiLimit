# Proteção de tentativas do vínculo por código curto (QA local)

## Escopo
A rota de código curto continua experimental e desabilitada sem a chave de laboratório explícita. Não houve publicação, migração em banco existente, alteração da tela ou acesso a dados de pessoas.

O limite anterior residia em cada instância da API, portanto reiniciar ou escalar instâncias reiniciava a contagem global. A proposta usa uma janela móvel compartilhada de 30 tentativas por 5 minutos no PostgreSQL. A decisão é atômica sob bloqueio de uma única linha, usando a hora do banco e sem guardar códigos, IPs ou identidades na tabela de orçamento. O limite existente de dez tentativas por dispositivo continua compartilhado entre QR e código curto. O código continua de uso único, com consentimento e aprovação do adulto. Falta da linha de orçamento resulta em indisponibilidade, nunca em liberação.

## Validação
- `cd backend/family && npm test`: banco local descartável PGlite e APIs in-memory. A nova regressão cria handlers separados para cada tentativa; a 31ª tentativa recebe 429; janela móvel libera entradas expiradas; cliente comum não vê/altera o orçamento; ausência da linha retorna 503; aprovação de outra família e reutilização falham.
- `node ../../tests/virtual/pairing-race.mjs /caminho/para/binarios/postgres`: PostgreSQL nativo descartável em loopback, 40 tentativas por quatro conexões concorrentes, 30 admitidas para verificação e 10 limitadas globalmente. Código válido fica indisponível até a expiração; aprovação e replay testados.
- Limite global pode causar indisponibilidade temporária se usuários autenticados esgotarem o orçamento. Para escala comercial, revisar limites por identidade e IP minimizado, retenção, distribuição, disponibilidade, configuração de chaves e teste contra abusos. A função de seis dígitos continua somente no laboratório.
- A alteração de retorno da função exige migração de compatibilidade se algum banco tiver aplicado a versão anterior. Este lote apenas reconstrói a fixture descartável, sem conectar a banco existente. Não implantar até revisar a migração e validar no PostgreSQL da versão de destino.
