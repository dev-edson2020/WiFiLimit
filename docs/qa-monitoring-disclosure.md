# Declaração de monitoramento infantil — preparação da loja

A configuração de todos os flavors passa a herdar a declaração de monitoramento infantil no manifesto principal. A verificação do APK empacotado deverá rejeitar valor ausente, incorreto ou duplicado. A origem da exigência é a [documentação oficial da Google Play](https://support.google.com/googleplay/android-developer/answer/12955211?hl=pt-BR), conferida em 31/12/2026.

**Teste local:** XML bem formado, exatamente uma declaração com valor correto no manifesto principal, sem duplicação na staging e sem nova permissão. O verificador AAPT teve sintaxe e exemplos de saída validados, mas não foi executado sobre um APK compilado após a mudança.

**Pendências para comercialização:** confirmar manifesto mesclado em todos os flavors, notificação persistente e ícone identificável, divulgação destacada e consentimento antes do VPN, descrição transparente da loja, privacidade e exclusão de conta no app/web, e testar revogação. A declaração não constitui aprovação da loja nem conformidade legal. [Política de monitoramento](https://support.google.com/googleplay/android-developer/answer/9888380?hl=pt-BR).
