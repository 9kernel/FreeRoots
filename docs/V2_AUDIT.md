# Auditoria inicial da V2

## Escopo e estado inicial

A inspeção partiu de `main` em `08be999`, alinhada a `origin/main`, sem alterações locais. O repositório contém dois módulos Gradle, `app` Android e `core` Kotlin/JVM. A interface usa Views e uma estrutura XML com navegação construída em código. Room está na versão 3, com migrações explícitas das versões 1 e 2. A versão mínima é API 26. Os catálogos expõem 83 idiomas. O CI verifica testes, análise estática, dependências e artefatos, com um trabalho separado para assinatura e outro para publicação.

Foram examinados os fluxos de árvore, diário, agenda, mapa, rotas, mídia, configurações, relatórios, backup e importação, os esquemas, testes, scripts e workflows. Os documentos de validação anteriores descrevem outras execuções e não substituem a validação desta revisão.

## Problemas confirmados

| Gravidade | Prioridade | Impacto | Evidência |
|---|---|---|---|
| Alta | P1 | Perda de texto em falha | `eventEditor` e vários formulários fecham antes de terminar a operação assíncrona. |
| Alta | P1 | Dados incorretos | `eventEditor` fixa a unidade de água no tipo inicial e mostra todos os campos para todos os tipos. |
| Alta | P1 | Plantio contado indevidamente | `saveTree` cria PLANTING para toda árvore nova, inclusive observada. Não há distinção persistente. |
| Alta | P1 | Histórico duplicado na tela | As consultas do diário incluem versões substituídas, embora os agregados já as excluam. |
| Alta | P1 | Próxima rega alterada indevidamente | Uma correção de qualquer tipo pode recalcular `nextWater`; uma nota comum não deveria fazê-lo. |
| Alta | P1 | Anexos trabalhosos e risco de arquivos órfãos | Fotos e áudio são adicionados após salvar a nota. As operações de arquivo e SQLite não são atômicas. |
| Média | P1 | Nota sem conteúdo | O editor aceita NOTE vazia e exige escolher entre todos os tipos. |
| Média | P1 | Vínculo incompleto | CareEvent tem árvore e área, mas não projeto direto. |
| Média | P1 | Digitação e erros | Datas e horas são entradas de texto com formato fixo. |
| Média | P1 | Mais navegação | Rotas e agenda ocupam abas, enquanto o diário fica no menu. Mais é um diálogo longo. |
| Média | P1 | Trabalho repetido | Cadastro exige nome e apresenta coordenadas e campos técnicos antes dos detalhes avançados. Sequência reaproveita valores por navegação entre editores. |
| Média | P1 | Rega pouco eficiente | O detalhe abre o editor genérico e não oferece quantidade desconhecida explicitamente. |
| Média | P1 | Diário pouco navegável | Não há pesquisa textual ou calendário mensal integrado. Os botões de mídia e correção se repetem por item. |
| Média | P2 | Localização indisponível | O pedido de posição exige GPS preciso; há tratamento de recusa e tempo limite, mas a entrada manual é proeminente. |
| Média | P2 | Desempenho em listas | Há paginação nas árvores e eventos, limites no mapa e consultas indexadas. Alguns seletores carregam todos os projetos e áreas. |
| Média | P2 | Estado após interrupção | A rota é persistida, mas o editor é reconstruído ao recriar a atividade e não conserva todo o rascunho. |
| Média | P2 | Privacidade e integridade de mídia | Fotos são reencodificadas e backups verificam caminhos e hashes. Faltam recuperação explícita de arquivos após interrupção e limite de entrada antes da decodificação. |
| Baixa | P2 | Seleção de idioma | A lista de 83 idiomas não oferece busca. |
| Baixa | P2 | Acessibilidade | Controles nativos têm texto e alturas mínimas em parte da interface. Faltam verificações específicas de telas pequenas, fonte ampliada e TalkBack. |
| Baixa | P2 | Estados desconhecidos | A soma de água usa zero quando não há quantidades registradas. Valores individuais são anuláveis. |
| Baixa | P2 | Arquitetura | MainActivity concentra navegação, permissões, componentes e operações. Os arquivos de telas compartilham estado por callbacks. |
| Baixa | P2 | Publicação | O workflow permite publicação manual, verifica HEAD e serializa uploads. Pushes na main ainda não publicam mediante configuração explícita. |

## Capacidades a preservar

O mapa usa MapLibre, regiões locais e sobreposições limitadas. As rotas têm estimativa local e provedores opcionais com consentimento. A agenda usa `ActivityPlan`, recorrência e conclusão transacional. A rega coletiva cria eventos individuais. As correções são novos eventos ligados por UUID. Backup ZIP com hashes e criptografia opcional preserva mídia e mescla por UUID. As exportações omitem coordenadas por padrão. Os testes existentes incluem migrações, relatórios, mídia, recorrência e escala sintética.

## Fricção observada no código

As contagens são estimativas de navegação, sem medição de interação física. Abrir uma árvore e registrar rega requer abrir o detalhe, abrir o editor e salvar, além da edição de campos. Uma nota global requer abrir o menu, o diário, adicionar evento e salvar. O cadastro a partir do início abre o formulário e salva, mas exige nome digitado e pode pedir localização. A agenda e o diário são acessados separadamente. O fluxo de foto ou áudio na nota exige salvar primeiro e voltar ao diário.

## Limites da auditoria

Não foram realizadas medições de bateria, precisão de GPS, uso externo ou revisão linguística humana nesta máquina. O estado da publicação remota não foi alterado. A disponibilidade de modelos e dispositivos é avaliada separadamente.

## Branch adicional examinada

A referência `origin/codex/tree-groups-wip` apontava para `12cf6c7`, um descendente direto da `main` original. Ela continha grupos persistentes de árvores, seleção de membros, programação e registros de rega, além de um documento de continuação. O trabalho estava incompleto. Não incluía esquema exportado da versão 4, textos dos recursos, integração ao menu/agenda, backup ou testes. Os grupos foram integrados seletivamente à V2 com esses complementos. O commit original foi preservado no histórico da integração e o documento de continuação está em [CONTINUATION_PROMPT.md](CONTINUATION_PROMPT.md).
