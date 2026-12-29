# Cliente familiar Android — etapa de integração

O app local continua inalterado na arquitetura de rede: sem INTERNET, sem endpoint ou credencial embutida. A nova biblioteca Kotlin ainda não é chamada por UI, serviço de VPN ou conta real.

## Três entregas técnicas
1. Cliente de protocolo Android para cadastro consentido, convite com dupla confirmação, revogação, perfis e seus aparelhos, políticas e relatórios. O transporte candidato aceita apenas origem HTTPS dedicada, sem redirecionamentos, sem segredo no código, com limites de corpo/tempo e mensagens de erro sanitizadas. Sessão obtida de adaptador de autenticação futuro; nunca de um ID no JSON.
2. Agrupamento de famílias com vários filhos/aparelhos e confirmação estrita: uma política publicada não comprova bloqueio. Uma confirmação ultrapassando dois minutos, futura, divergente ou ausente não aparece como bloqueio aplicado. Perfis vazios e aparelhos sem perfil são tratados como tal.
3. Checkpoint local de dispositivo: revisão recebida separada da revisão confirmada, prevenção de rollback/conteúdo contraditório, reserva monotônica de sequência de relatório antes de transmitir, gravação atômica com compare-and-set e revogação após resposta autenticada. Timeout não deve ser interpretado como lista vazia. Nenhum token, nome de filho, SSID ou localização é persistido pelo checkpoint. Não ativa VPN nem muda PIN, cota ou modo de supervisão silenciosamente.

## Próxima integração real
- Selecionar ambiente exclusivo de staging, confirmar custos e condições comerciais, implantar API e banco com TLS e autenticação.
- Definir login verificado do responsável e sessão pseudônima do dispositivo, convite por QR e confirmação mútua. Não usar credenciais de outros apps.
- Conectar cliente e armazenamento ao controller local autorizado; garantir que relatórios refletem confirmação real do monitor, não intenções. A política permanece por aparelho e continua offline; nenhuma quota compartilhada ainda.
- Implementar painel familiar com dados reais, testar dois telefones e um responsável com três perfis. Se necessário, sincronizar sequência de relatórios na recuperação do vínculo de um dispositivo sem checkpoint.
- Somente então adicionar INTERNET ao pacote de staging, revisar privacidade/consentimento e publicar versão remota.

A versão pública de desenvolvimento não oferece pareamento remoto. Não há novos serviços contratados nem banco implantado.
