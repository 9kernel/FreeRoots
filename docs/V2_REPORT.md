# Relatório da FreeRoots V2

## Resumo executivo

A V2 reorganiza os fluxos de campo para cadastro, rega e diário, preservando a operação local. O esquema 4 incorpora grupos de árvores e vínculos adicionais. A identificação botânica e a transcrição têm contratos extensíveis e permanecem desabilitadas no aplicativo até validação.

## Estado inicial e problemas corrigidos

A revisão partiu de `main` em `08be999`, sem alterações locais. A referência adicional `origin/codex/tree-groups-wip` em `12cf6c7` continha grupos parcialmente integrados. O trabalho foi incorporado seletivamente com persistência, interface e cobertura adicional.

A auditoria encontrou formulários genéricos, localização e nomes obrigatórios, contagens indevidas de plantios, correções duplicadas no diário, regas alteradas por notas, fechamento prematuro de formulários e anexos adicionados depois de salvar. Os fluxos novos tratam essas situações, preservam o histórico e permitem registrar dados desconhecidos.

## Funcionalidades e arquitetura

- Início, mapa, árvores, diário e mais formam a navegação principal. O painel e as ações contextuais levam diretamente aos registros de campo.
- Cadastro rápido e sessões persistentes permitem espécies e posições desconhecidas. A rega rápida aceita quantidade desconhecida e valores configuráveis.
- Notas aceitam texto, fotos e áudio antes de salvar. Os arquivos passam por validação, área temporária e recuperação de falhas.
- O diário reúne calendário, histórico, pendências e programação. Correções mantêm seus vínculos e anexos herdados. Consultas são paginadas ou limitadas por intervalo.
- Grupos persistentes permitem regas coletivas. O mapa usa agrupamento e consulta por região visível. Rotas, relatórios, estações fotográficas e gravações existentes foram preservados.
- O módulo `core` contém regras e contratos independentes de Android. A interface Views usa componentes e editores específicos. Room continua como fonte de verdade.

## Dados e dependências

A migração 3 → 4 preserva UUIDs e correções, acrescenta o tipo de cadastro e cria grupos e vínculos. Os cadastros anteriores recebem o tipo plantio, pois o esquema antigo não distinguia observações. O usuário pode corrigir o tipo na edição. As migrações anteriores continuam registradas. Backups antigos permanecem importáveis. Exportações continuam omitindo coordenadas por padrão. O esquema exportado está em `app/schemas`.

Nenhuma biblioteca de execução foi adicionada ou removida do aplicativo. As ferramentas opcionais de botânica têm dependências próprias e ficam fora do APK.

## Comparação de fluxos

As contagens são estimativas pela estrutura da interface, sem ensaio com usuários.

| Fluxo | Antes | Depois |
|---|---|---|
| Nota global | Menu, diário, adicionar, salvar | Início, nota rápida, salvar. Pelo botão flutuante, abrir e escolher nota |
| Rega de árvore | Abrir árvore, abrir editor genérico, salvar | Abrir árvore, regar, salvar |
| Plantio | Abrir formulário, preencher nome, salvar | Início, plantio, salvar com padrões |
| Próxima muda | Reabrir e preencher formulário | Registrar próxima na sessão |
| Consulta de um dia | Acessar histórico ou agenda separadamente | Diário, calendário, selecionar dia |

## Inteligência artificial e voz

O experimento isolado oferece scripts para obtenção, verificação, conversão, quantização, embeddings, catálogo e comparação. A conversão e a inferência real ainda não foram executadas. O ambiente tem memória disputada por emuladores e processos externos, sem as bibliotecas opcionais ou conjunto de imagens licenciado para avaliação. Não há métricas próprias de precisão, energia ou latência. Veja [BOTANICAL_AI.md](BOTANICAL_AI.md), [MODEL_LICENSES.md](MODEL_LICENSES.md) e [MODEL_BENCHMARKS.md](MODEL_BENCHMARKS.md).

A gravação existente foi preservada. O contrato de reconhecimento local e as preferências estão preparados. O provedor atual informa indisponibilidade de transcrição. Veja [SPEECH_RECOGNITION.md](SPEECH_RECOGNITION.md).

## Validação e riscos

Os 15 testes JVM e os 20 testes instrumentados passaram. A última execução de `scripts/test.sh --connected` levou 175 s no emulador API 30. O lint e o Detekt passaram em 207 s. O lint registrou 0 erros e 139 avisos. O validador expôs 83 de 83 idiomas. A análise OSV verificou 117 componentes Maven e não encontrou correspondências na consulta realizada. As ferramentas Python passaram em 5 testes.

O APK de depuração passou de 61.083.852 para 64.202.499 bytes na medição disponível, aumento de 3.118.647 bytes, aproximadamente 5,1%. A geração local levou 482 s e produziu APK release de 59.130.644 bytes e AAB de 25.287.426 bytes. O bundle passou na validação do bundletool. Os artefatos release locais estão sem assinatura. A verificação de alinhamento ELF passou.

Ensaios físicos de GPS, bateria, TalkBack e revisão linguística humana continuam necessários. Novas strings têm tradução em português brasileiro e fallback explícito nos demais idiomas. A consulta de mapa limita a 2.000 pontos por região visível. Em áreas densas, amplie o mapa para ver outros pontos.

## Documentação e reprodução

Consulte [V2_AUDIT.md](V2_AUDIT.md), [V2_ROADMAP.md](V2_ROADMAP.md), [V2_PROGRESS.md](V2_PROGRESS.md), [V2_ARCHITECTURE.md](V2_ARCHITECTURE.md), [V2_TEST_PLAN.md](V2_TEST_PLAN.md) e [V2_BENCHMARKS.md](V2_BENCHMARKS.md).

```bash
scripts/validate-translations.sh
scripts/test.sh --connected
scripts/lint.sh
./gradlew :app:runtimeDependencyInventory
python3 scripts/dependency-report.py --fail-on-findings
python3 -m unittest discover -s tools/botanical-poc -p 'test_*.py'
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
scripts/generate-release.sh
python3 scripts/verify-artifacts.py
```

## Commits locais

Na branch `codex/freeroots-v2`, os commits de implementação são `06a1ccf` para contratos e experimentos, `df028b6` para dados e migração, `504c2cc` para a interface e `1bb7513` para o fluxo de distribuição. A documentação e os ajustes finais seguem em um commit separado. Os commits usam a identidade local Codex.

## Revisão e distribuição

Revise o diff, os relatórios e a migração antes de enviar a branch. O workflow publica somente na faixa interna quando habilitado explicitamente e quando as verificações, assinatura, credenciais e versão permitirem. A execução manual permanece disponível. As instruções estão em [RELEASE.md](RELEASE.md). Não houve push nem publicação nesta execução.
