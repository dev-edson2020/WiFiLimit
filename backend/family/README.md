# Contrato familiar — backend local testável

**Não implantado e sem credenciais reais.** O Android e o painel web ainda não estão conectados a esta API. Este diretório contém um protótipo de PostgreSQL/RLS que pode ser testado sem Docker, sem projeto Supabase, sem custo de hospedagem e sem dados pessoais, usando PGlite WASM.

## Executar os testes
Node.js 24:
```sh
npm ci --ignore-scripts --no-audit --no-fund
npm test
```

- `schema.prototype.sql`: tabelas com RLS e grants mínimos, funções em schema privado, transições de convites de cinco minutos, limites por identidade, revisão monotônica e revogação. Funções usam security invoker, parâmetros e credencial de serviço somente no servidor. As identidades de pais e aparelhos devem ser cadastradas por serviço autorizado após consentimento. O esquema **não** deve ser aplicado a um projeto existente sem revisão.
- `family-api.mjs`: interface HTTP real testada em memória, com autenticação injetada, validação de JSON e campos, rejeição de IDs de ator no corpo, token de convite gerado no servidor, confirmação de status/revisão, acesso filtrado por vínculo, sem retorno de tokens em listagens e respostas sem cache. Inclui adaptador para validar a sessão via Auth do Supabase usando chave publicável e diferenciar o aparelho anônimo do responsável permanente. Ele não provisiona contas nem usa chaves secretas.
- `family.test.mjs`: base em memória, roles/identidades de teste, `auth.uid()` simulado apenas no teste. Verifica SQL, RLS, rotas HTTP e autenticação injetada. Não se conecta a contas, dispositivos ou bancos reais.

## Próximas etapas antes de liberar
1. Criar projeto **dedicado** autorizado (não usar o banco de outros apps); revisar custo e região.
2. Gerar e aplicar migração em ambiente de desenvolvimento; executar advisors, revisar grants, roles, sessão e RLS reais. Testar transações concorrentes com conexões distintas, pois PGlite usa conexão exclusiva e não simula rede ou concorrência real.
3. Integrar registro de responsável autenticado e dispositivo consentido por sessão anônima distinta, revogação de sessão e rate limiting também na borda; definir recuperação de conta e tratamento de abuso.
4. Hospedar handler em serviço com TLS e conexão Postgres **somente no servidor**. Service-role/segredos nunca no Android, painel web ou repositório. Inserir apenas projetos e chaves autorizados. CORS restrito aos domínios aprovados; não publicar wildcard.
5. Integrar QR, confirmação mútua, armazenamento seguro das credenciais, confirmação de aplicação no Android e painel real. A VPN continua dependente da autorização explícita do sistema; botão de parada/revogação permanece visível.
6. Rodar testes e auditoria de segurança na infraestrutura de staging e teste físico em dois aparelhos; sem isso, não prometer controle remoto funcional.

Documentação: https://pglite.dev/docs/ ; https://supabase.com/docs/guides/database/postgres/row-level-security ; https://supabase.com/docs/guides/auth/auth-anonymous ; https://supabase.com/docs/guides/auth/jwts . 

## Servidor e cadastro com consentimento
- `/v1/register` recebe a versão do aviso e consentimento afirmativo. A função confiável do servidor deriva o UUID e o tipo de identidade da sessão Supabase verificada, registra um único papel por identidade e rejeita conversão implícita entre responsável e dispositivo. O identificador de aviso `family-alpha-v1` é **provisório**; o texto e fluxo de consentimento comercial ainda precisam de revisão.
- `transport.mjs` e `server.mjs` preparam a execução em serviço Node com pool Postgres pequeno, transação por consulta e `SET LOCAL ROLE family_backend`. A role deve ser criada por administrador, NOLOGIN, sem BYPASSRLS, e concedida a um **login dedicado** `family_api`; nunca usar credencial do banco root/postgres. A role tem permissões apenas de tabelas/funções do modo familiar. Não usar projeto de outro aplicativo.
- `DATABASE_URL` dedicada, certificado CA, URL Supabase e chave publicável são variáveis de ambiente (veja `.env.example`); os segredos reais não ficam no repositório. TLS para Postgres com certificado e hostname, sem opção de desativar validação.
- O listener padrão é somente loopback; bind externo exige configuração explícita de proxy TLS. CORS não aceita wildcard: a origem do painel precisa ser definida exatamente. O listener não inicia sem configuração completa. Não iniciar em produção sem migração e auditoria reais.
- Este protótipo tem **28 testes locais aprovados**, incluindo transação e liberação do pool com cliente falso, autenticação/consentimento, RLS sem BYPASSRLS, limites por identidade, revogação, sequência de relatórios e fluxo HTTP de loopback. A conexão Postgres e Supabase reais ainda não foram testadas (sem projeto/credenciais).
- `family-client.mjs` prepara o cliente do painel sem simulação: exige URL HTTPS e sessão fornecida por Auth, não salva token no browser, rejeita redirecionamentos, diferencia configuração enviada/confirmada/report desatualizado. `openapi.json` registra as nove rotas da API. O painel existente não foi conectado.
- Resultado final local desta etapa: **30 testes aprovados** (SQL/RLS, API, transporte HTTP, papel de banco sem BYPASSRLS e cliente de rede). O teste de integração usa apenas loopback e credenciais fictícias.

## Perfis de filhos (protótipo local)
O responsável verificado pode criar/renomear perfis e organizar vínculos consentidos existentes em um perfil. A listagem é escopada por responsável; filhos/dispositivos não recebem nomes ou perfis dos irmãos. A chave estrangeira composta impede associação acidental com outra família. Testes incluem três perfis, quatro dispositivos e políticas independentes; revogação remove o aparelho da lista ativa. A interface cliente pode agrupar relatórios com confirmação explícita; relatórios desatualizados permanecem desconhecidos. Não existe controle familiar remoto implantado nem cota compartilhada entre aparelhos nesta fase.
