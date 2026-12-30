# Lote funcional 2 · escopo e decisões

## PIN do responsável

Ajustes → Alterar PIN requer sessão comercial válida e desbloqueada de responsável e PIN local configurado. A troca usa ParentPinStore.verify, limitação de tentativas e save condicionado ao identificador da credencial verificada. A sessão e o PIN do roteador ficam fora da operação. Laboratório sem sessão comercial mantém a ação indisponível. Testar em emulador limpo com identidade sintética e sem serviços externos.

## Tempo extra de hoje

O contrato de family_policies não possui bônus. QuotaRuntime zera o adicional ao receber a regra e RemoteReading rejeita uma leitura com extra local. O modal continua indisponível. tests/functional2/bonus.test.mjs é uma proposta executável em memória, sem rotas.

Proposta de migração para revisão separada

1. Aprovar o fuso IANA do aparelho supervisionado, registrado e estável durante o dia da concessão, com relógio confiável no servidor. Bloquear em caso de divergência ou ausência. Expirar na próxima meia-noite civil, inclusive em dias de 23 ou 25 horas.
2. Criar tabela privada de concessões por link_id referenciando family_links, com chave de idempotência única por vínculo, dia local, fuso, instantes de emissão e expiração, minutos (15, 30 ou 60) e revisão. Aplicar RLS e vedar acesso direto do cliente. Testar primeiro em banco descartável.
3. Em transação, autenticar responsável proprietário do vínculo ativo, bloquear vínculo e política, validar revisão e teto diário de 1.440 minutos incluindo limite permanente. Repetir chave idêntica devolve o recibo anterior. Conflito exige releitura. Incrementar revisão sem mudar limite, pausa ou horário. Negar após revogação.
4. Versionar contrato de sincronização e relatório antes de liberar aparelhos compatíveis. Persistir adicional e expiração com checkpoint. Evitar reaplicação após reinício e retrocesso do relógio. Pausa e horário prevalecem. Só confirmar concessão após relatório compatível. Testar concorrência, offline, virada do dia, revogação e restauração. Desligar concessões por flag antes de reverter e aguardar expiração das existentes.

## Velocidade

SpeedProbe é restrito a 127.0.0.1 e sem ligação com a tela. O teste JVM usa servidor efêmero, mediana de três latências HTTP, download de 1 MiB e upload aleatório de 256 KiB com confirmação de bytes. Resultados de loopback não estimam a conexão do usuário.

Antes de habilitar, aprovar serviço HTTPS dedicado, região e orçamento, sem cookies, conta ou redirecionamento. Informar que o provedor vê o IP e que o teste consome dados. Não armazenar IP, SSID, corpo ou identificadores. Usar conteúdo incompressível, descartar upload, desabilitar cache, limitar tempo total inclusive escrita, permitir cancelamento e evitar troca para dados móveis. Validar em rede controlada com diferentes enlaces, latência, perda e servidor saturado. Definir tamanho adaptativo e distinguir latência HTTP de ICMP. Para dez mil ensaios deste tamanho prever cerca de 9,77 GiB de saída e 2,44 GiB de entrada mais protocolo e operação. Exigir limites por origem, limite global, alertas de custo e interrupção por orçamento.
