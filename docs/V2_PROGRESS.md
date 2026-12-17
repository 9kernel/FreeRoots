# Progresso da V2

## Auditoria e linha de base

- Inspeção concluída em `main`, commit `08be999`, sem alterações locais iniciais. Achados, gravidade e prioridades em [V2_AUDIT.md](V2_AUDIT.md).
- A análise estática de base passou em 3 min 36 s. A execução inicial de testes conectados terminou em 12 min 25 s sem dispositivo compatível, pois o único emulador disponível tinha API 24 e o mínimo do app é 26.
- Uma segunda tentativa em emulador dedicado API 35 encontrou falhas de foco do sistema durante a execução. Foi criado um emulador dedicado API 30 para nova validação. O emulador de outro projeto permaneceu intacto.

## Implementação

- Integrados seletivamente os grupos da antiga branch `codex/tree-groups-wip`, commit `12cf6c7`, com esquema, recursos, agenda, backup e testes. O commit original permanece no histórico da integração.
- Esquema Room 4, migração explícita, distinção entre plantios e observações, vínculos de projeto, grupos e eventos, correções e exportação com privacidade.
- Navegação de cinco destinos, painel, cadastro rápido, sessão de plantio persistente, rega rápida e formulários específicos. Diário reúne notas com anexos, linha do tempo, calendário e agenda.
- Melhorias no mapa, cuidados coletivos, crescimento, rotas, notificações, traduções e análise estática. Rascunhos de mídia têm recuperação e compensação de falhas.
- Contratos de fala e identificação local e ferramentas experimentais de botânica foram adicionados. Inferência e transcrição permanecem indisponíveis no aplicativo até validação.
- Preparação de publicação interna condicionada no CI, sem execução de publicação ou envio remoto.

## Validação

- Passaram 15 testes JVM e 20 testes instrumentados no emulador API 30. A execução final levou 175 s.
- Lint e Detekt passaram em 207 s. O lint registrou 0 erros e 139 avisos. A validação de traduções passou em 83 idiomas.
- A consulta OSV não encontrou correspondências entre 117 componentes Maven. Os 5 testes Python passaram.
- A geração de APK e AAB sem assinatura passou em 482 s. O bundletool e a verificação de alinhamento ELF passaram.
- A medição com 100 mil árvores e 1 milhão de eventos está em [V2_BENCHMARKS.md](V2_BENCHMARKS.md). Os limites de IA, hardware e acessibilidade permanecem documentados.

Resultados e decisões estão em [V2_REPORT.md](V2_REPORT.md). Os critérios de testes manuais constam de [V2_TEST_PLAN.md](V2_TEST_PLAN.md).
