# WiFi Limit — ambiente fechado de testes gratuito

Decisão de produto: não contratar plano pago, não reutilizar dados dos outros aplicativos e não colocar dados de crianças reais no ambiente experimental.

## Status verificado em 29/12/2026
- Neon PostgreSQL, plano Free, 1 GB, projeto exclusivo `wifilimit-staging-db`, banco `wifilimit_staging`, região Virginia, sem cartão. A configuração dos outros projetos Supabase e Vercel não foi alterada.
- Render exigiu cartão para verificação; não utilizado. Vercel Functions foi preparado, mas a criação do projeto exigiu autenticador; não há API Vercel implantada. O painel visual Vercel existente permaneceu independente.
- **Neon Functions online**: [verificação de saúde HTTPS](https://br-quiet-band-blj5q9n0-wifilimitstaging.compute.c-17.us-east-1.aws.neon.tech/health). Respondeu `{"ok":true}` após revogação da chave de implantação.
- [GitHub Actions — implantação e teste online](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52568058602): 45 testes locais, conexão TLS com login mínimo real, cenários HTTP com duas famílias, três perfis e quatro aparelhos FICTÍCIOS, consentimento das duas partes, concorrência de revisão, confirmação do aparelho simulado, isolamento e revogação. Todos aprovados; nenhuma ação foi aplicada a um celular físico.
- Chave de implantação criada com escopo exclusivo e armazenada em ambiente GitHub restrito à branch de implantação. **Revogada** após os testes; nenhum segredo está no código público. Qualquer cópia dessa chave tornou-se inválida. Não manter nem reutilizar tokens administrativos no runtime.
- Atores sintéticos expiram em 05/01/2027 às 13:51 (Brasília). Os tokens brutos dos testes foram descartados e os vínculos fictícios revogados. O endpoint nunca abre cadastro público; nova fase precisa de identidades de teste emitidas em canal seguro.

## Arquitetura
`backend/family/staging-neon.mjs` é a entrada Node.js/Fetch em Neon Functions. Apenas a branch de staging conhecida é aceita; as credenciais embutidas pelo provedor são substituídas por login dedicado `family_api` ou valores inertes para serviços não utilizados. A saúde consulta o banco e confirma a role `family_backend` NOLOGIN/NOBYPASSRLS. TLS valida certificado e hostname. Origem web é bloqueada, nenhum dado de navegação é coletado. O servidor usa hashes de tokens, não senhas, e estado confirmado por revisão monotônica. O adaptador Vercel e o Blueprint Render ficam como alternativas, não ambientes ativos.

A evidência da execução única e seu script de teste estão no [commit da implantação](https://github.com/dev-edson2020/WiFiLimit/commit/dd91c6bad57fda93799a1eb8fe1e8b56e9d69ff1). A execução foi restrita à branch de QA; não habilita implantação automática com credenciais permanentes.

## Próximas etapas / gates
1. Integrar variante Android de staging com endpoint HTTPS e identidades temporárias emitidas com consentimento; manter APK local regular separado, sem INTERNET.
2. Testar dois celulares reais, vinculação, múltiplos perfis e aparelhos, confirmação remota, pausa, limite, perda da rede, retorno, revogação e liberação local. Teste de backend **não** equivale a controle de rede físico.
3. Antes de vender, projetar autenticação real para pais e dispositivos, política de privacidade, proteção de dados e consentimento explícito; revisar cotas e hospedagem de produção, aprovação da Google Play e compatibilidade iOS.

Fontes técnicas: https://neon.com/docs/introduction/plans ; https://neon.com/docs/compute/functions/environment-variables ; https://neon.com/docs/manage/api-keys ; https://vercel.com/docs/functions/runtimes/node-js .

## Atualização de 29/12 — segunda sessão de QA
A sessão sintética original foi substituída por quatro identidades temporárias isoladas (dois testadores adultos e dois atores de smoke), expiração 31/12/2026 às 13h23 (Brasília). [Workflow de rotação](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52575014805) verificou saúde e bloqueio anônimo, sem modificar o banco nem suas credenciais. A chave Project-scoped de implantação foi **revogada**; HTTPS e acesso das duas novas identidades não registradas continuaram válidos. Smoke de pareamento, confirmação, isolamento e revogação passou via HTTPS; vínculos fictícios revogados. Nenhum token bruto foi colocado em código, workflow ou logs. O APK de laboratório separado foi entregue para validação física exclusivamente em aparelhos adultos. O APK local sem INTERNET continua intacto.
