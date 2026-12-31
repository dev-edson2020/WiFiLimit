# Diário criptografado de renovação — QA

Implementação separada do cofre de sessão v1. Nenhum caller ativo, de modo
que o login existente não muda antes de validação da API real.
- AES-256/GCM no Android Keystore, IV aleatório, AAD por origem HTTPS.
  Preferências privadas guardam somente envelope cifrado e autenticado.
  Nenhum token em logs. O PIN continua separado.
- Leitura de registro inclui versão CAS, sessão e candidato pendente,
  inclusive quando sessão antiga expirou durante recuperação. Falha de
  integridade ou chave faltante não vira registro vazio nem autoriza sobrescrita.
- Migração experimental: ler o cofre v1 intacto, sem apagá-lo, e copiar
  sessão válida apenas se diário ainda não existir. A confirmação de uso
  da nova sessão e remoção do cofre anterior são passos da integração real.
- Antes de enviar rotação, persistir candidato atomicamente; aceitar apenas
  transição para o mesmo candidato confirmado, sem mudança de papel.
  Apagar localmente só por versão esperada após logout explícito; revogação
  remota de ambas as credenciais continua necessária.
- Bloqueio de concorrência no único processo familiar; processo separado do
  roteador nunca usa o diário. Se houver uso multiprocesso, exige IPC ou
  armazenamento com transações realmente multiprocesso.

Teste instrumentado exclusivamente em emulador descartável: grava e lê
sessão v1 fictícia, cria diário, simula resposta perdida após escrita,
reabre outra instância, recupera mesmo candidato, recusa CAS antigo,
confirma cofre legado preservado, testa limpeza e corrupção / transplante
de ciphertext entre origens. Não é teste de morte real de processo nem
autenticação Google real; prova reabertura e integridade da persistência.
Não requer nenhuma conta real, nenhum servidor remoto.
