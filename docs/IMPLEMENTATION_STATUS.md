# Estado da implementação

Este registro descreve a versão anterior à V2. Consulte [o relatório da V2](V2_REPORT.md) para o estado atual.

**FreeRoots 0.1.0 · 16 de dezembro de 2026**

| Área | Estado | Evidência e escopo |
|---|---|---|
| Ambiente, dependências e build | Testada | Debian 13 x86-64, Temurin 21, SDK 36, Gradle Wrapper 8.13, ADB e emulador Android 16. |
| Navegação principal, painel e tema | Testada | UI Espresso, capturas no emulador e dados do Room. |
| Plantio, edição e inventário | Testada | UUID, paginação, consulta Room, pesquisa e arquivamento. |
| Plantio em sequência | Implementada | Reutiliza informações comuns e permite capturar fotos e coordenadas por árvore. |
| Projetos, áreas e plantios coletivos | Implementada | Áreas hierárquicas, pontos/polígonos, lotes e individualização. |
| Diário, correções e medidas | Testada | Integração Room verifica registros cronológicos e correções na agregação. |
| Fotografias e comparação | Testada | Integração exercita JPEG, miniatura e backup. Captura nativa do emulador gerou JPEG e miniatura em modo avião. |
| Pontos fotográficos | Implementada | Pontos locais com referência, azimute, galeria e lembretes únicos ou recorrentes. A captura atualiza o próximo lembrete. |
| Notas de áudio | Testada | Gravador gerou M4A e abriu a reprodução no emulador. A audição e qualidade em hardware físico estão pendentes. |
| GPS e proximidade | Testada | Geodesia, caixa espacial, azimute e raio testados. Localização injetada no emulador em modo avião. Precisão no campo pendente. |
| Bússola e navegação externa | Implementada | Orientação por direção e distância, com alternativa textual. |
| Mapas locais, on-line e regiões | Testada | Base OpenFreeMap renderizada; região salva em MBTiles e reaberta em modo avião. Importação raster independente implementada e pendente de teste visual com outros arquivos. |
| Rotas e manutenção em campo | Testada parcialmente | Planejamento local e busca opcional por distância viária com até 24 cálculos do provedor. BRouter e endpoint HTTPS exigem configuração e validação em campo. |
| Regas e agenda | Implementada | Recorrência individual e diário. Seleções de árvores recebem programação em lote ou registros individuais de rega em uma transação. A validação da versão atual está no relatório de validação. |
| Atividades recorrentes | Implementada | Títulos personalizados, intervalos em dias e tempo de cuidado. A conclusão cria a próxima ocorrência em uma transação e preserva o histórico. |
| Catálogo de espécies | Implementada | Dados manuais e busca GBIF sob demanda. Revisão taxonômica multilíngue pendente. |
| Estatísticas | Implementada | Sobrevivência confirmada, totais, regas, estimativas, séries de plantio e médias mensais de altura e diâmetro por espécie e árvore. A árvore permite comparar duas medições em ordem cronológica. As séries excluem medições corrigidas. |
| Backup e restauração | Testada | Restauração criptografada com mídia, senha incorreta, preservação de registros, duplicidade e rejeição de arquivo adverso. |
| Interoperabilidade | Testada | Round trip de JSON, CSV, GeoJSON, KML e GPX e verificação de supressão de coordenadas em GeoJSON. |
| Relatórios | Implementada | JSON por projeto e área, diário, medições e estatísticas em JSON ou CSV. A seleção de área inclui descendentes. Veja [formatos](REPORTS.md). |
| Internacionalização e RTL | Testada | 83 catálogos, verificação estrutural, inspeção inicial em 12 idiomas e 2 pseudolocalizações. Revisão linguística humana pendente. |
| Escala | Testada | 100 mil árvores e 1 milhão de eventos em SQLite no Android 16. Medições em `dist/performance-reports/`. |
| Acessibilidade em dispositivos físicos | Pendente | Layout lógico RTL, nomes de controles, alternativas textuais, contraste e escala no projeto. TalkBack e campo físico pendentes. |
| CI, Play interno e GitHub Releases | Implementada, publicação pendente | Repositório remoto criado. A primeira execução do CI falhou na verificação de dependências e na criação do emulador, com correções locais. O envio ao Play exige os cinco segredos e o cadastro do app. A produção não é promovida automaticamente. |
| Teste no Xiaomi Android 15 | Testada parcialmente | Câmera, microfone, tema, idioma, plantio sem GPS, seis testes instrumentados e navegação principal passaram. A posição GPS real não foi obtida; precisão no campo ainda depende de sinal e condições externas. Relatório físico em `dist/test-reports/physical-phone/REPORT.md`. |
| Primeiros passos | Implementada | Orientação local no primeiro acesso sem inventário, reaberta pela ajuda. |
| Alguns fluxos avançados | Pendente | Demonstração removível. Veja [limitações](KNOWN_LIMITATIONS.md). |

A validação desta etapa está em [VALIDATION_2026-12-16.md](VALIDATION_2026-12-16.md). Os relatórios anteriores de teste e cobertura em `dist/` registram o que foi exercitado. Simulação de GPS e desempenho no emulador não substituem ensaios em campo.
