# Sprint 1C — PIN do responsável (0.4.0-alpha01)

- PIN local opcional de seis algarismos, criado pelo responsável com confirmação; sequências simples e números repetidos não são aceitos. Não existe PIN de fábrica ou senha armazenada em texto puro.
- Verificador PBKDF2-HMAC-SHA256 com 210.000 iterações, salt aleatório de 128 bits, comparação em tempo constante. Armazenamento privado no aplicativo; backup desabilitado; derivação executada fora da thread de interface. Nenhum PIN enviado à rede.
- A cada alteração de limite, tempo extra, reinício de teste, iniciar/parar controle, alterar/remover PIN, é solicitada autorização específica. A digitação de um PIN correto não abre uma sessão de edição permanente. A notificação abre o app para parada quando PIN está configurado; ação de parada antiga sem autorização é rejeitada.
- Cinco erros: pausa de 30 segundos, estado salvo. Tempo monotônico no mesmo boot e relógio de parede após reinício; relógio manipulado entre boots, aparelho com root, debug/ADB ou remoção/limpeza de dados continuam riscos.
- Diálogo de PIN com dígitos mascarados, sem persistir os dados de digitação; capturas do diálogo desabilitadas.
- Android continua permitindo revogação/desconexão da VPN, desinstalação e outras configurações. Não há bloqueio oculto do sistema nem garantia contra contorno. Em emergência, desconectar VPN nas configurações. Não existe recuperação remota de PIN nesta alfa.

## Validação física
1. Atualizar por cima da alfa anterior. Configurar PIN de seis dígitos e confirmar.
2. Tentar alterar limite, adicionar minutos, zerar contador e iniciar/parar: PIN incorreto não realiza a ação; PIN correto executa apenas aquela ação.
3. Testar cinco erros, esperar 30 segundos e verificar novo acesso; reabrir o app durante a espera.
4. Com PIN ativo, verificar que a ação da notificação abre o app para confirmar a parada, em vez de liberar sem autorização.
5. Alterar PIN (requer o anterior), testar PIN antigo e novo; remover com autorização. Confirmar persistência após fechar e reabrir.
6. Repetir bloqueio de um minuto, parada autorizada, tempo extra e desligar Wi-Fi para verificar 4G/5G. Teste em aparelho próprio; apenas depois avaliar uso dos filhos.
7. Se houver problema, interromper o teste e desconectar a VPN no Android (Samsung: Configurações > Conexões > Mais configurações de conexão > VPN > WiFi Limit > Desconectar).

Referências: https://developer.android.com/reference/javax/crypto/SecretKeyFactory ; https://developer.android.com/reference/android/os/SystemClock .

## Evidência técnica (29/12/2026)
- Código compilado: `21947a50afd70a5aa17053ca03459b834487df88`. Registro de credencial versionado para impedir alteração/remoção baseada em uma verificação antiga.
- Gradle testDebugUnitTest, assembleDebug e lintDebug aprovados: 49 testes unitários, zero falhas/erros e 10 avisos de lint (dependências e sugestões KTX); a UI e o armazenamento Android precisam de validação física.
- APK 0.4.0-alpha01-dev (code 5), assinatura v2 com certificado original. SHA-256: `9910fb49e28be0790c413289396a0404c6cabdc05d69c6316748394aacd805de`.
- [APK de teste verificado por HTTP 200 e hash](https://raw.githubusercontent.com/dev-edson2020/WiFiLimit/6ba958377225309bd350a3e760bdf5dd9b84f6a6/downloads/WiFiLimit-v0.4.0-alpha01-dev.apk).

## Alfa 0.4.0-alpha02
A troca de tema do painel Android usa botão tonal de 48 dp com símbolo de sol para ativar o tema claro e lua para ativar o escuro. Ícone vetorial, cor adaptada ao tema e descrição acessível; nenhuma mudança no PIN, contagem ou VPN.
