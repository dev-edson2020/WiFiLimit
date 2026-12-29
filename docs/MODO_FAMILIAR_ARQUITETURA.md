# Modo familiar — planejamento técnico e contrato de segurança

**Estado:** o controle local funciona como alfa Android. Pareamento remoto ainda não foi provisionado. O código em `domain/family` é um contrato de domínio puro e testável, não um serviço ativo nem substituto de autenticação do servidor.

## Experiência desejada
1. Responsável entra numa conta própria. No aparelho supervisionado, escolhe-se vincular com consentimento visível; o aplicativo continua exibindo proteção e mecanismo de parada/revogação do sistema.
2. Responsável gera convite de curta validade e apresenta QR no aparelho a vincular. O aparelho confirma explicitamente a associação; o responsável confirma o candidato. Sem dupla confirmação, não existe vínculo.
3. Após o vínculo, o responsável ajusta cota e horário e visualiza somente status resumido/tempo diário. O aparelho supervisionado aplica a configuração local quando está autorizado a usar VPN; sem conexão conserva a última política válida e nunca autoriza silenciosamente VPN ou modo sempre ativo.
4. Desvincular por qualquer lado encerra a autorização de novos comandos. Sem controle oculto, rastreamento de localização, captura de navegação ou bypass da autorização do Android.

## Modelo proposto
- `parent_profiles`: somente a conta autenticada do responsável; vínculo e consentimento explícito, sem nomes de crianças obrigatórios.
- `devices`: identidade autenticada distinta por aparelho (pseudônimo), nome escolhido pelo responsável somente se desejado.
- `pairing_invites`: token aleatório de 192 bits (apenas hash no servidor), validade 5 minutos, estado OPEN/CLAIMED/APPROVED/REVOKED. Criação por responsável autenticado, claim pelo dispositivo autenticado, aprovação pelo mesmo responsável. Transições atômicas com condição no estado atual e relógio do servidor; não confiar no relógio do cliente. Nunca expor os hashes de convites pela API de dados; expiração e limite de tentativas no serviço.
- `family_links`: vínculo aprovado; acesso autorizado somente ao responsável e dispositivo específico. Revogação efetiva impede novas escritas e leituras remotas.
- `device_policies`: versão inteira crescente por vínculo; cota 1..1440 min; regra de dias/horário; pausa manual; histórico de tempo resumido, opcional e minimizado.
- `device_reports`: apenas identificador pseudônimo, tempo usado, estado de controle e horário do relatório. Sem tráfego, SSID, MAC, localização, conteúdo ou dados móveis. Retenção limitada e opção de exclusão.
- `policyAcknowledgement`: revisão aplicada, rejeitada ou pendente; mostra "enviado" separadamente de "confirmado pelo aparelho". Revisões antigas e dirigidas a outro vínculo/dispositivo são rejeitadas. Perda de conexão não autoriza novas ações.

## Backend e regras
Uma instância Supabase dedicada é candidata para Auth e Postgres/RLS. Existem projetos de outros aplicativos na conta; não reutilizar banco de produção ou credenciais compartilhadas. Nenhum projeto criado, custo contratado ou tabela remota alterada nesta etapa.
- Serviço deve derivar identidade e autorização da sessão autenticada, nunca do ID declarado no JSON ou de claims editáveis pelo cliente. Se usar identidade anônima no dispositivo, distingui-la de responsável verificado; ambos ainda podem ter role authenticated.
- RLS por vínculo ativo em cada tabela exposta; negar leitura ou alteração por terceiros. Grants mínimos explícitos. Nenhuma chave service_role ou segredo no Android, no GitHub público ou no painel web.
- Consumir convite, gravar vínculo e revogá-lo em uma transação consistente. Funções privilegiadas restritas a schema privado e roles necessárias; nunca publicar função que contorne RLS sem verificações de identidade/ownership.
- Testar tentativas de adulterar IDs, tokens vencidos, replay/concorrência, outra família, revogação, sessão expirada, perda de conexão, rollback de revisão e ausência de consentimento.
- Android precisa permissão INTERNET apenas na futura integração; atualmente não há comunicação remota. O painel Vercel continua prévia estática; antes de uso comercial, confirmar hospedagem apropriada e custos.

Referências oficiais revisadas: https://supabase.com/docs/guides/database/postgres/row-level-security ; https://supabase.com/docs/guides/auth/auth-anonymous ; https://supabase.com/changelog.md .

## Protótipo de backend local validado em 29/12/2026
- `backend/family/schema.prototype.sql` e `family-api.mjs`: estrutura SQL e contrato HTTP executáveis em ambiente isolado. RLS/grants fechados, funções privadas security invoker de servidor, convite de cinco minutos, controle de tentativas por identidade, dupla confirmação, vínculo ativo, revisões com compare-and-set, status confirmado pelo aparelho, sequência de relatórios e revogação.
- Testes com PGlite Postgres em memória e sessões fictícias: 20 aprovados. Provas de acesso negado a outra família, token inválido/vencido/repetido, tentativa de alterar ator por JSON, revogação, revisão/relatório fora de ordem. Útil como fundação para staging, não garante segurança em produção.
- Não há projeto dedicado provisionado nem dados pessoais enviados. A API não está exposta na Vercel ou no Android. O próximo passo exige infraestrutura dedicada, login, consentimento, testes reais de RLS e concorrência e pareamento em dois aparelhos.

## Complemento de integração
O backend local agora inclui cadastro com aviso/consentimento e papel único derivado da sessão, role dedicada sem BYPASSRLS testada, transações limitadas à própria aplicação, listener HTTP com origem HTTPS explícita, configuração TLS/Postgres sem credenciais reais e cliente de painel que distingue política enviada de confirmação do dispositivo. Contrato OpenAPI para nove rotas. **30 testes backend locais aprovados**. Um servidor dedicado, registro/login reais, implantação com TLS, integração Android e testes em dois aparelhos ainda são necessários.
