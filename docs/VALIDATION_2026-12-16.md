# Validação de continuidade — 16 de dezembro de 2026

## Alterações

- Programação de rega para árvores selecionadas e registro de uma visita de rega por árvore. A operação em lote é transacional e conserva o diário existente.
- Gráficos de médias mensais de altura e diâmetro por espécie, com contagem de medições e alternativa textual. Medições corrigidas são excluídas da média.
- Orientação de primeiros passos para inventários vazios, acessível novamente pela ajuda.
- Correções locais para a primeira execução do CI, incluindo hashes dos marcadores de plugins, criação do dispositivo virtual sem interação e desativação das animações para Espresso.

## Resultados

| Comando | Resultado |
|---|---|
| `scripts/validate-translations.sh` | Aprovado, 83 de 83 idiomas expostos. Traduções automáticas aguardam revisão humana. |
| `scripts/test.sh --connected` | Aprovado no Android 16 com páginas de 4 KiB e de 16 KiB. Em cada configuração, 10 testes instrumentados e 10 testes JVM aprovados. |
| `scripts/lint.sh` | Aprovado. Android Lint registrou 0 erros e 63 avisos. Detekt passou com a linha de base de 47 ocorrências. |
| `scripts/generate-release.sh` | Aprovado em 6 s de execução Gradle com cache local. Bundletool validou o AAB. |
| `python3 scripts/verify-artifacts.py` | Aprovado, incluindo alinhamento ELF de 16 KiB para bibliotecas de 64 bits. |
| `sha256sum -c SHA256SUMS` em `dist/` | Os três arquivos passaram. |

A rodada final de 4 KiB com cache levou 19 s no Gradle. A rodada final de 16 KiB levou 20 s no Gradle e a análise estática levou 9 s. Esses tempos dependem do cache e do emulador. O teste de escala instrumentado usa dados sintéticos em banco de teste.

## Artefatos locais

| Arquivo | Bytes | Assinatura |
|---|---:|---|
| `dist/freeroots-debug.apk` | 63.469.522 | Depuração |
| `dist/freeroots-release.apk` | 58.686.739 | Sem assinatura |
| `dist/freeroots-release.aab` | 24.988.617 | Sem assinatura |

Os hashes estão em `dist/SHA256SUMS`. A versão do aplicativo permanece 0.1.0.

## Limites

A primeira execução remota do CI falhou antes dos testes. A resolução dos plugins foi verificada localmente com o repositório do Gradle Plugin Portal, e a criação do AVD foi testada localmente. O CI corrigido ainda depende de um novo envio ao GitHub para execução remota.

Os testes atuais cobrem a abertura dos primeiros passos pela ajuda. O acionamento automático em uma instalação física nova, a precisão de GPS e bússola em campo, TalkBack e a publicação assinada no Google Play continuam pendentes. O aplicativo usa os campos existentes para programação em lote. Grupos persistentes vinculados continuam pendentes.

## Continuidade — rotas viárias e CI

- A ordenação por distância viária pode ser ativada ao escolher o menor percurso e um provedor BRouter. A busca avalia até 24 trajetos e conserva a melhor geometria obtida. O envio de coordenadas ao endpoint HTTPS exige confirmação.
- `scripts/test.sh --connected` passou no emulador Android 16 de 4 KiB, com 10 testes instrumentados e 12 testes JVM. A rodada Gradle levou 20 s. O algoritmo foi testado com um provedor simulado.
- `scripts/lint.sh` passou em 6 s após a validação das coordenadas da resposta do provedor. Os 83 catálogos passaram na validação.
- `scripts/generate-release.sh` e `python3 scripts/verify-artifacts.py` passaram com cache local. Os artefatos são de depuração ou sem assinatura de publicação.
- A resolução Gradle passou em um diretório de cache de metadados novo em 73 s. Os hashes acrescentados foram comparados com o Maven Central ou Google Maven. A compilação reutilizou as saídas locais.
- A sequência completa levou 36 s com cache local. O comando do CI com `test lint detekt :app:runtimeDependencyInventory` também passou no cache de metadados novo.
- A execução remota anterior falhou porque o emulador não encontrou o AVD. O CI agora define um diretório explícito, verifica o arquivo do AVD e encerra a espera se o processo falhar.
- A qualidade de rotas reais e o desempenho do BRouter e de endpoints HTTPS seguem pendentes de teste com provedores configurados. O CI remoto precisa confirmar esta revisão.

## Continuidade — crescimento individual

- A ficha da árvore abre séries mensais de altura e diâmetro e permite comparar duas medições do diário em ordem cronológica. Valores ausentes permanecem sem diferença calculada.
- O teste de integração verifica a exclusão da medição original após uma correção e a separação por árvore.
- Os 83 catálogos passaram na validação. `scripts/test.sh --connected` passou com 10 testes instrumentados e 12 testes JVM no Android 16 de 4 KiB. `scripts/lint.sh`, a geração dos artefatos e a verificação de integridade passaram. A sequência levou 45 s com cache local.
- A comparação visual em dispositivo físico permanece pendente.

## Continuidade — pontos fotográficos

- O banco passa à versão 2 com uma migração explícita. O teste instrumentado recria o esquema exportado da versão 1 e verifica a preservação dos dados após a atualização.
- A integração verifica vínculo de fotos, avanço do lembrete, restauração, remoção do ponto sem apagar fotografias e supressão de coordenadas na exportação.
- Os 83 catálogos passaram na validação. No Android 16 de 4 KiB, `scripts/test.sh --connected` passou com 11 testes instrumentados e 12 testes JVM. A sequência de testes, análise estática e geração e verificação dos artefatos levou 41 s com cache local.
- A entrega de notificações de pontos fotográficos depende das permissões e do agendamento do Android. A captura e a orientação da câmera em campo ainda precisam de teste físico.

## Continuidade — relatórios

- Relatórios JSON e CSV preservam os UUIDs e as correções. A exportação usa paginação por identificador e data, com escopo de área incluindo descendentes.
- Os testes instrumentados verificam escopo, privacidade, proteção de células CSV e paginação de eventos com o mesmo horário. Os 83 catálogos passaram na validação.
- `scripts/test.sh --connected` passou com 13 testes instrumentados e 12 testes JVM no Android 16 de 4 KiB. A análise estática, geração e verificação dos artefatos passaram em uma sequência de 43 s com cache local.

## Continuidade — atividades e tempo de cuidado

- A versão 3 acrescenta títulos, intervalos de repetição e minutos de cuidado. As migrações desde as versões 1 e 2 foram testadas com esquemas exportados.
- Os testes verificam a próxima ocorrência, a rejeição de conclusão duplicada, a duração corrigida e a restauração dos dados.
- Os 83 catálogos passaram na validação. No Android 16 de 4 KiB, `scripts/test.sh --connected` passou com 15 testes instrumentados e 13 testes JVM. Análise estática e geração e verificação dos artefatos passaram em 45 s com cache local.
