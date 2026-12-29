# WiFi Limit — ambiente fechado de testes gratuitos

Decisão do Edson: não contratar plano pago e não utilizar dados ou bancos dos demais aplicativos. Os dois projetos Supabase existentes permanecem inalterados.

## Arquitetura de staging escolhida
- Serviço Node.js gratuito no Render (não é produção, hiberna após 15 minutos sem tráfego; pode demorar a acordar). Blueprint isolado em `deploy/staging/render.yaml`, plano free, deploy automático desligado. Nenhuma alteração no painel Vercel existente.
- Banco PostgreSQL exclusivo `wifilimit_staging`. Pode ser Render Free, que expira após 30 dias, ou Neon Free dedicado. Só dados fictícios para teste, nada de dados reais de crianças. Nenhum custo adicional, cartão, upgrade ou serviço de pagamento autorizado.
- Senhas de banco separadas: administrador só durante provisão via computador autorizado, jamais no serviço; login `family_api` sem privilégios de administração e role `family_backend` NOLOGIN/NOBYPASSRLS em transação. Provisionamento exige banco vazio, nome exato e confirmação explícita. Usa TLS com certificado e hostname verificados, sem aceitar modo inseguro; em Render use URL externa, restringindo rede aos IPs necessários.
- Identidades artificiais de teste: dois responsáveis e quatro aparelhos, tokens aleatórios de 256 bits exclusivos, válidos por até sete dias. Servidor recebe somente hashes dos tokens e papéis atribuídos no servidor. Não há autenticação simulada aberta, cadastro público, credenciais de produção ou crianças reais. Toda associação exige consentimento e confirmação.
- API/saúde: `/health` só informa OK quando consegue consultar o banco com a role correta e o ambiente está vigente. Sem acesso originado de sites, sem cookie, sem log de credenciais, sem coleta de tráfego.

## Procedimento de provisão
1. Entrar no Render via GitHub e autorizar somente o repositório WiFiLimit. Confirmar custo $0.
2. Criar banco PostgreSQL vazio e exclusivo chamado `wifilimit_staging`, plano Free, mesma região da API; somente IPs necessários para provisão e serviço. Não abrir banco de outro app.
3. Em computador autorizado, usar a URL administrativa externa em variável secreta `FAMILY_STAGING_ADMIN_URL` e confirmação `FAMILY_STAGING_PROVISION_CONFIRM=CREATE_DEDICATED_EMPTY_STAGING`, executar `npm run provision:staging` dentro de `backend/family`. O script cria roles e esquema atomicamente e gera arquivos locais privados `.env.staging.runtime` e `.env.staging.clients`. Nunca commitar, logar ou transmitir credenciais em texto desnecessário.
4. Criar serviço web via Blueprint isolado `deploy/staging/render.yaml`, inserir somente variáveis do arquivo runtime no cofre de ambiente do Render; a URL administrativa e tokens de aparelhos não entram no serviço. Confirmar $0 antes de aplicar e verificar `/health` HTTPS. Autorizar acesso de rede do serviço; retirar o IP administrativo depois.
5. Integrar um APK **de staging separado** com o endpoint HTTPS e credenciais de teste fornecidas por canal privado. Nunca embutir token/credencial no APK público. Validar dois aparelhos, três perfis, consentimento, revisão, estado confirmado, revogação e ausência de acesso cruzado. APK regular continua local, sem INTERNET.
6. Encerrar/renovar o ambiente conforme necessidade e orçamento, sem renovação paga. Banco de testes expira após 30 dias na oferta Render. O recurso comercial exige autenticação de usuários reais, revisão de privacidade/consentimento, hospedagem confiável e testes físicos.

O código e o contrato de provisão são auditáveis separadamente da criação da conta. Testes locais e PostgreSQL real em CI são infraestrutura descartável; não equivalem à publicação do serviço online.

Fontes: https://render.com/docs/free — https://render.com/docs/blueprint-spec — https://render.com/docs/postgresql-creating-connecting.

## Evidência de execução
- 38 testes locais de contrato, autorização, transporte e autenticação de staging passaram.
- [CI PostgreSQL real](https://github.com/dev-edson2020/WiFiLimit/actions/runs/52554279779): 2 cenários completos, zero falhas/erros/skip. Banco PostgreSQL 17 descartável, login limitado sem privilégio de administrador, duplo consentimento, dois responsáveis, três perfis, quatro aparelhos, isolamento de famílias, confirmação, concorrência de duas conexões e revogação.
- Render recusou a criação de um banco sem cartão para verificação de identidade. Decisão: não cadastrar cartão nem contratar plano pago. A integração Neon foi autorizada por Edson e o recurso de armazenamento exclusivo `wifilimit-staging-db` foi criado no plano Free, região iad1, 1 GB e sem cartão, sem conectar outros projetos.
- Adaptador Vercel Functions em `backend/family/api/index.mjs`, isolado do painel web existente. 43 testes locais aprovados. A função ainda precisa ser publicada e configurada com login restrito; **banco criado não equivale a API ativa**.
- A implantação Vercel deve ser em projeto separado, dedicado apenas ao teste pessoal não comercial. Não conectar credenciais de proprietário ao ambiente implantado; habilitar somente variáveis de runtime depois da provisão e validar a saúde HTTPS e o isolamento dos atores fictícios.
- Neon: https://neon.com/docs/introduction/plans ; https://vercel.com/marketplace/neon ; https://vercel.com/docs/functions/runtimes/node-js .
