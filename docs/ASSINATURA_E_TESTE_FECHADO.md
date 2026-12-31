# Assinatura comercial e validação física

**Escopo:** WiFi Limit Android, pacote `br.com.edson.wifilimit`. DEV e Laboratório têm identificadores distintos. O aplicativo Controle dos Pais permanece independente.

## Assinatura e custódia

A criação de uma chave exclusiva foi aprovada pelo titular. Uma primeira tentativa ficou sem recuperação comprovável após reinicialização do ambiente temporário; seu certificado não deve ser usado. Antes de gerar a substituição, definir armazenamento durável sob o usuário de computador de confiança e cópia de recuperação independente. Não distribuir ou cadastrar fingerprints antes de confirmar a abertura do keystore a partir da cópia de segurança. Não registrar senha, chave privada, cópia descriptografada nem caminhos de credenciais no Git/CI/chat. Não usar o certificado debug de runners.

A assinatura do primeiro APK instalado para testes e a assinatura final da Play Store precisam de uma estratégia compatível de atualização. Preferir o uso da própria chave de assinatura no Play App Signing (importação oficial), com chave de upload separada, quando a conta Play Console for configurada. Registrar somente o fingerprint público SHA-1 para OAuth Android do pacote apropriado; manter os clientes DEV/Laboratório intactos. Não atribuir ao certificado de upload a identidade do aplicativo distribuído pelo Play.

## Compilação e conferência

- Compilar `commercial` explicitamente, sem assinatura, com origem autorizada e audiência OAuth pública. Não abrir opções ou servidores de laboratório em APK comercial. O candidato com origem .invalid foi compilado e verificado em CI.
- Conferir commit/árvore, hash SHA-256 do APK não assinado e guard de manifesto/DEX.
- Assinar localmente com helper `scripts/sign_verified_candidate.py` em ambiente Linux privado, após conferir certificado, hash e arquivos de credenciais privados. O helper valida alinhamento, assinatura e identidade do payload, sem transmitir segredos. Em Windows, usar ferramentas oficiais equivalentes e checagens de ACL; não executar helper POSIX como se fosse um verificador Windows.
- Google Play: upload de AAB e estratégia de assinatura oficial de loja são etapa própria, não publicar automaticamente.

## API de teste fechada

`scripts/package-closed-test-upgrade.mjs` gera SQL aditivo sem rede para a **única** base dedicada de autenticação fechada. Guarda exige nome e proprietário exatos, roles restritas, baseline conhecida, grafo vazio e ausência das migrações; trava escritas e executa renovação + exclusão em uma transação. Rejeita banco errado, estado parcialmente migrado, reexecução ou dados existentes. Ensaiado em PostgreSQL descartável, com hash de saída ce6e1bcace9f90d343d2032d120a5eeb00844562c82f743b1d460afed7bdc804. Não reexecutar bootstrap, usar banco de outro aplicativo, nem promover implantação sem aprovação e revisão específicas. O ambiente autorizado é temporário e restrito a um adulto. Não é infraestrutura comercial.

## Teste físico após registrar OAuth e atualizar API autorizada

1. No aparelho do responsável, instalar somente o APK assinado validado, entrar com Google e PIN, fechar/abrir e confirmar sessão; não usar credenciais de outra aplicação.
2. Em um Android voluntário de teste, aceitar convite e consentimento, conferir notificação visível, atualizar e desvincular. Usar perfis fictícios.
3. Em Wi-Fi, confirmar que bloqueio e liberação ocorrem fisicamente; testar dados móveis, troca de rede, modo avião, tempo extra, revogação/recuperação e reinício. Nunca bloquear chamadas de emergência nem deixar bloqueio ativo ao terminar.
4. Testar roteadores autorizados por modelo/firmware, sem presumir compatibilidade. O modo de roteador e o modo familiar não devem alterar regras um do outro.
5. Validar exclusão sem afetar outras famílias, acesso fora do app, política/termos, segurança dos dados e manutenção. Compra única (R$ 19,90) e teste PRO de 7 dias precisam de integração e verificação reais antes da venda.

Referências oficiais:
- https://developer.android.com/studio/publish/app-signing
- https://support.google.com/googleplay/android-developer/answer/13327111
- https://developer.android.com/google/play/billing/lifecycle/one-time
