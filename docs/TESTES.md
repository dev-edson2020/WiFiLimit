# Plano de testes e critérios de aceite

## Unitários (domínio)
Cota começa com 120 minutos; conta apenas Wi-Fi + tela ativa/desbloqueada + proteção ativa; não conta 4G/5G, desconexão, rede desconhecida, tela apagada, tela bloqueada ou lapsos de processo. Mudança de SSID não reinicia cota. Transição de dia zera bônus e consumo. Data regressiva não concede cota. Tempo extra e alteração de limite preservam consumo. Bloqueio decidido apenas com cota esgotada, Wi-Fi e proteção ativa.

## Integração em celular físico (gate obrigatório)
1. Configurar 1 min. Tela ligada no Wi-Fi: contador avança. Bloquear tela 30 s: não avança.
2. Retomar até atingir limite: navegador e aplicativos não navegam pelo Wi-Fi; verificar estado do app.
3. Desativar com PIN: ícone VPN some e conexão volta sem reiniciar. Repetir várias vezes, inclusive após erro.
4. Esgotar novamente: desligar Wi-Fi; dados móveis continuam livres. Voltar ao Wi-Fi deve manter cota.
5. Conectar outra rede Wi-Fi: não zerar cota. Reiniciar processo/aparelho: preservar cota e indicar autorização ausente.
6. Testar limite, pausa manual, tempo extra e mudança de data. Simular rede instável e revogação pelo Android.
7. Testar acessibilidade, toque 48dp, contraste e textos em ambos os temas. Confirmar que chamadas móveis de emergência não dependem do fluxo de bloqueio; Wi-Fi calling precisa de validação.
8. Confirmar que desinstalar ou sair não deixa VPN presa. Nenhuma coleta de tráfego ou credenciais em logs.

## Evidência
Registrar versão, modelo Android, horário e resultado por caso. Teste lógico nunca substitui execução física. A prévia visual da Sprint 0 não controla rede.
