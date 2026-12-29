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
