# WiFi Limit — acesso comercial aprovado

**Decisão 29/12/2026 20h57 Brasília:** Edson aprovou entrar com Google uma vez para o responsável, usar PIN/biometria para abrir a área protegida depois e QR Code para vincular o aparelho supervisionado, sem criar conta para a criança. A credencial longa continua exclusiva do Laboratório. Não confundir PIN local com senha ou credencial do servidor.

## Fluxo planejado

1. Responsável seleciona Entrar com Google. Android Credential Manager recebe ID token, após consentimento. A API deve verificar assinatura, emissor, audiência exata, expiração e desafio nonce de uso único. O identificador é o Google sub imutável.
2. O servidor cria identidade do responsável e sessão aleatória de 256 bits, armazenando apenas hash. O Android guarda sessão cifrada em Android Keystore. Após configurar PIN local de seis dígitos, a área responsável pode ser aberta com PIN ou biometria onde disponível. A biometria é opcional e nunca substitui a autorização remota. O PIN não é enviado ao servidor.
3. Responsável gera QR Code: contém exclusivamente convite aleatório já existente, válido por até 5 minutos; nunca sessão da conta, nome, e-mail, PIN ou senha. Tela de convite protegida contra prints. A criança instala o mesmo app, seleciona Vincular aparelho e escaneia. Scanner delegado ao Google Play Services; fallback de colar convite apenas se leitura indisponível.
4. A API aceita QR válido, consentimento e cria identidade do aparelho sem conta Google infantil. O vínculo só se torna ativo após aprovação explícita do responsável. VPN continua dependente de consentimento Android e comandos autenticados.
5. Sessões opacas expiram em 30 dias; renovação rotaciona token e invalida anterior. Sign-out revoga. Revogação de vínculo continua bloqueando comandos e deve liberar proteção no aparelho. Renovação e perda/recuperação de sessão em segundo plano são gates obrigatórios antes de produção.

## Implementação desta etapa — não implantada

- QR no Laboratório: geração do convite existente com ZXing e leitura nativa pelo Google Code Scanner. Não requer permissão de câmera do WiFi Limit, não expõe o QR em telas espelhadas, não aceita URL arbitrária e não remove consentimento nem aprovação. Fallback Colar convite preservado. O aparelho no Laboratório ainda usa a credencial de teste.
- Backend opcional separado: `backend/family/schema.commercial-auth.sql`, `commercial-auth.mjs`, `commercial-web.mjs`. Migração a ser aplicada **somente em banco vazio/dedicado comercial**, não na Neon de laboratório. Verificação real da assinatura via Google Auth Library, proteção de nonce, cadastro atômico de dispositivo por convite, sessões com hash, expiração, rotação e revogação. Exige limitador distribuído de abuso injetado; configuração incompleta não deve publicar rotas.
- Android: cliente HTTP HTTPS sem redirecionamento para as rotas comerciais, wrapper de Google Credential Manager, cofre de sessão opaca com AES-GCM Android Keystore, gate local reutilizando verificador/throttle do PIN e biometria Android compatível. O formulário comercial só é ativado por configuração explícita das propriedades Gradle públicas `wifiCommercialOrigin` e `wifiGoogleClientId`; sem elas, a entrada do Laboratório continua no fluxo antigo, sem falsas opções de login. A área comercial utiliza cofre e gate de responsável, sem misturar sessões de teste. A próxima validação deve ocorrer com backend dedicado e OAuth real.
- Os testes locais verificam autorização, nonce não reutilizável, isolamento, QR sem cadastro livre, aprovação, expiração e revogação. Nenhum token Google real ou dado infantil usado.

## Google Auth Platform — teste fechado (29/12/2026)

- Projeto dedicado: [WiFi Limit](https://console.cloud.google.com/auth/overview?project=wifi-limit), ID `wifi-limit`. Configuração de identidade e termos autorizados pelo proprietário; modo **Testando**, um único testador adulto cadastrado. Nenhum plano pago ativado.
- Cliente Android de teste: pacote `br.com.edson.wifilimit.staging`, SHA-1 `21:BA:61:80:02:CB:35:B6:B0:CD:70:E1:1D:DE:CF:BC:A2:36:4D:B5`. ID público `718676310166-hnvn5hk44rg7lehm351h6p0m5mnte5of.apps.googleusercontent.com`.
- Cliente Web para audiência do token: ID público `718676310166-oslp12gkpva0ufr3tq4inu8h8vqideqj.apps.googleusercontent.com`. Sem origens JS nem redirecionamentos; o servidor verifica ID token, não solicita código de autorização nem usa segredo OAuth.
- A conta de teste, o e-mail de suporte e eventual segredo permanecem fora do repositório. O projeto não está publicado; novo cliente Android e assinatura definitiva serão necessários antes da Play Store.
- Código da etapa validado no commit `f1148aca925cfd75bdd93148ad7e983be26fff60`: 148 testes Android, 50 API e 9 em emulador (sem falhas), lint sem erros. QR em emulador validado; login real, scanner físico, API HTTPS com banco separado e limitador distribuído ainda pendentes. Não publicar APK até pedido explícito do proprietário.

## Configuração e gates externos

- Criar/identificar projeto Google Cloud dedicado (não reaproveitar conta/OAuth de outro aplicativo), declarar tela de consentimento, escopos mínimos de identidade, público/testadores adultos. Registrar cliente Android com pacote e impressão digital SHA-1 do certificado apropriado; registrar cliente Web OAuth para audiência do ID token. IDs públicos podem ser configurados no build; segredo OAuth jamais no APK/repo.
- Provisionar ambiente comercial dedicado e configurar backend HTTPS, rate limiter distribuído, migração, armazenamento de sessões e revisão de segurança. A autenticação existente do Laboratório permanece intacta. Não ativar acesso comercial até validar IDs e backend. Não criar serviço pago, não publicar na Play sem autorização.
- Integrar a entrada comercial e sessão persistente à área familiar, teste de PIN e biometria com fallback, recuperação segura, renovação em segundo plano e casos de erro; testar dois Android físicos. Em caso de falta de câmera/Play Services mantém opção acessível de colar convite. Revisar consentimento e privacidade comercial, incluindo crianças, com dados fictícios até validação.
- O visual proposto e as capturas serão apresentados para aprovação sem enviar APK a cada mudança.

Referências oficiais: [Credential Manager / Google](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation), [validação de ID token](https://developers.google.com/identity/sign-in/android/backend-auth), [Google Code Scanner](https://developers.google.com/ml-kit/vision/barcode-scanning/code-scanner).
