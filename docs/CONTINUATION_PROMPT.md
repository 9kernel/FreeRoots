# Registro histórico

Este arquivo foi preservado da branch de grupos de árvores. As instruções abaixo registram o contexto daquela etapa. Consulte [V2_REPORT.md](V2_REPORT.md) para o estado atual.

# Prompt completo para continuar o FreeRoots

Copie este arquivo inteiro para uma nova conversa com um assistente de programação, ou peça ao assistente para ler `docs/CONTINUATION_PROMPT.md` no repositório. A especificação original está no fim deste arquivo.

## Contexto e tarefa

Continue o desenvolvimento integral do aplicativo Android FreeRoots a partir do estado real deste repositório. Trabalhe de forma autônoma, implemente e teste o que falta conforme a especificação original e o arquivo `AGENTS.md`. Preserve os trabalhos existentes e registre as decisões e limitações. O usuário pediu que o estado atual fosse salvo no repositório local. Não envie ao remoto nem publique o aplicativo sem nova autorização explícita.

O repositório original estava em `/home/debian/Documentos/meu/apps/FreeRoots`. Em casa, use o caminho onde você o salvou. Este arquivo acompanha o código na branch local `codex/tree-groups-wip`. A última versão validada antes desse trabalho era o commit `08be999` na `main`. A branch contém uma implementação parcial de grupos persistentes de árvores. O código parcial ainda não foi validado e pode não compilar. Preserve a branch até concluir a integração.

## Como retomar

1. Leia `AGENTS.md`, `README.pt-BR.md`, `docs/IMPLEMENTATION_STATUS.md`, `docs/KNOWN_LIMITATIONS.md`, `docs/VALIDATION_2026-12-16.md` e a especificação abaixo. Inspecione `git status --short --branch`, `git log -8 --oneline` e `git diff main...HEAD`. Confira o ambiente antes de assumir que os testes anteriores ainda valem.
2. Revise os commits e a implementação contra todos os requisitos da especificação. Faça uma lista verificável de requisitos atendidos, pendentes e dependentes de hardware ou credenciais. Não declare conclusão com base apenas em testes existentes.
3. Conclua os grupos persistentes de árvores iniciados em `data/TreeGroups.kt`, `ui/TreeGroups.kt`, `Inventory.kt`, `InventoryMigrations.kt`, `CareRecording.kt`, `GroupWateringSchedule.kt` e `TreeScreens.kt`. Confira a compilação e integre as telas ao menu, a agenda e os lembretes locais. Adicione os textos aos recursos e catálogos. Verifique edição, membros ativos, arquivamento, rega individual por membro, correções e atualização da próxima rega do grupo.
4. Atualize o esquema Room 4 e teste a migração 3→4 e todas as versões anteriores suportadas. Inclua grupos e vínculos no backup/restauração e na exportação JSON com escopo e privacidade. Preserve UUIDs e histórico de correções. Teste restauração, isolamento de membros e exclusão de notas e coordenadas quando solicitado.
5. Continue os demais requisitos ainda incompletos identificados na auditoria. Consulte as limitações documentadas, incluindo regras sazonais e semanais de cuidados gerais, revisão linguística, acessibilidade e validação em campo. Não trate testes de emulador como prova de precisão física. Não crie dados de demonstração em produção.
6. Use JDK 21, Android SDK 36, Build Tools 35.0.0 e o Gradle Wrapper do projeto. Consulte `docs/BUILD.md` e `scripts/local-env.sh` para configuração. No Linux, com um emulador ou aparelho autorizado conectado, execute os comandos abaixo. Registre tempos, resultados, dispositivo e limitações. Se uma verificação falhar, investigue e corrija antes de declarar conclusão.

```sh
source scripts/local-env.sh
adb devices
scripts/validate-translations.sh
scripts/test.sh --connected
scripts/lint.sh
scripts/generate-release.sh
python3 scripts/verify-artifacts.py
(cd dist && sha256sum -c SHA256SUMS)
```

7. Revise o diff, exclua credenciais e arquivos gerados ignorados do versionamento, atualize a documentação e faça commits locais claros. Após validar a branch, integre à `main` local conforme autorização do usuário. Não use `git push`, publique na loja ou compartilhe coordenadas sem autorização específica.
8. Entregue um relatório em português com o que funciona, comandos e resultados atuais, artefatos, limites e pendências. Identifique explicitamente validações físicas, traduções humanas e assinatura/publicação que ainda dependam de recursos externos.

## Especificação original completa

# FreeRoots — Desenvolvimento completo de aplicativo Android internacional

## 1. Missão

Atue como engenheiro de software sênior, arquiteto de sistemas, desenvolvedor Android, especialista em geoprocessamento, UX/UI, segurança, internacionalização, acessibilidade, QA e DevOps.

Sua missão é desenvolver integralmente um aplicativo Android chamado provisoriamente **FreeRoots**.

Não entregue apenas exemplos de código, protótipos, interfaces estáticas ou planos de implementação. Execute efetivamente o desenvolvimento, instale as dependências necessárias, configure o ambiente, implemente as funcionalidades, execute os testes, corrija os problemas encontrados e gere os artefatos finais do aplicativo.

Trabalhe de maneira autônoma. Tome decisões técnicas fundamentadas, documente essas decisões e avance pelas etapas até que o aplicativo esteja funcional.

Não declare uma funcionalidade concluída sem implementá-la e verificá-la.

## 2. Contexto e inspiração

O aplicativo será inspirado no trabalho do brasileiro Hélio da Silva, conhecido por transformar áreas degradadas em espaços arborizados e documentar seus plantios ao longo dos anos por meio de cadernos e fichários.

O objetivo é transformar a metodologia tradicional de anotações de campo em uma ferramenta digital moderna, facilitando:

- Documentação dos plantios.
- Localização geográfica das mudas.
- Acompanhamento do crescimento.
- Organização das atividades de manutenção.
- Registro de fotografias.
- Preservação da memória ambiental.
- Planejamento de rotas de cuidado.
- Monitoramento da sobrevivência das árvores.

O aplicativo será destinado a praticantes de jardinagem de guerrilha, voluntários ambientais, coletivos de arborização, pequenos agricultores, pesquisadores, jardineiros e pessoas interessadas em recuperação ambiental.

O projeto deverá atender usuários de qualquer país, respeitando diferentes idiomas, culturas, condições climáticas, legislações e ecossistemas.

Não utilize comercialmente o nome, imagem ou identidade de Hélio da Silva sem autorização. Sua trajetória serve como inspiração conceitual.

## 3. Princípios obrigatórios

- Offline-first.
- Local-first.
- Privacy-first.
- Global-first.
- Zero backend próprio.
- Código aberto, com licença compatível com todas as dependências.
- Baixo consumo de bateria.
- Baixo consumo de memória.
- Interface simples e acessível.
- Compatibilidade com dispositivos Android modestos.
- Independência de serviços proprietários obrigatórios.
- Preservação dos dados durante décadas.
- Ausência de publicidade.
- Ausência de rastreadores.
- Ausência de telemetria invasiva.
- Ausência de cadastro obrigatório.
- Ausência de assinaturas obrigatórias.
- Ausência de servidores próprios.

A internet poderá ser utilizada para carregar mapas, baixar dados cartográficos, pesquisar espécies, calcular rotas por serviços externos opcionais e realizar backups em serviços escolhidos pelo usuário.

Todas as funcionalidades essenciais deverão continuar disponíveis sem conexão.

## 4. Preparação automática do ambiente

Antes de iniciar o desenvolvimento, inspecione o ambiente operacional e o conteúdo existente no diretório do projeto.

Identifique:

- Sistema operacional.
- Arquitetura do processador.
- Memória RAM.
- Espaço disponível.
- Versão do Java.
- Android SDK.
- Gradle.
- Kotlin.
- Android Build Tools.
- Android Platform Tools.
- ADB.
- Emuladores disponíveis.
- Git.
- Dependências já instaladas.

Considere que o ambiente principal poderá ser Debian Linux com KDE.

Instale e configure automaticamente as dependências necessárias que estiverem ausentes, preferencialmente em diretórios do usuário e utilizando fontes oficiais.

Configure, quando necessário:

- OpenJDK compatível com a versão do Android Gradle Plugin.
- Android SDK Command-line Tools.
- Android SDK Platform.
- Android SDK Build Tools.
- Android Platform Tools.
- Android Emulator.
- Imagens de sistema Android.
- Gradle Wrapper.
- Kotlin.
- Git.
- Python para scripts auxiliares.
- Ferramentas de análise estática.
- Ferramentas de testes automatizados.
- Ferramentas para manipulação de traduções.
- Android NDK e CMake, somente se necessários.

Verifique a compatibilidade entre todas as versões.

Utilize versões estáveis e fixe as versões das dependências para garantir builds reproduzíveis.

Verifique os requisitos atuais do Google Play para target SDK e publicação.

Não realize alterações destrutivas no sistema, não sobrescreva projetos existentes e não execute comandos privilegiados sem autorização quando ela for necessária.

Crie scripts reproduzíveis:

```text
scripts/setup-environment.sh
scripts/build.sh
scripts/test.sh
scripts/lint.sh
scripts/validate-translations.sh
scripts/generate-release.sh
```

Documente a instalação manual como alternativa.

## 5. Stack tecnológica

Utilize preferencialmente:

| Tecnologia | Responsabilidade |
|---|---|
| Kotlin | Linguagem principal |
| Android Views + XML | Interface gráfica |
| Material Components | Design system |
| Room | Persistência de dados |
| SQLite | Banco de dados local |
| MapLibre Native | Renderização cartográfica |
| OpenFreeMap | Provedor inicial de mapas, sujeito à validação dos termos |
| CameraX | Captura de fotografias |
| LocationManager | Localização GPS |
| SensorManager | Bússola |
| WorkManager | Tarefas periódicas |
| AlarmManager | Lembretes locais, quando necessário |
| DataStore | Preferências |
| Kotlin Coroutines | Concorrência |
| Kotlin Flow | Atualização reativa |
| Kotlin Serialization | Importação e exportação |
| Storage Access Framework | Backup e restauração |
| JUnit | Testes unitários |
| Espresso | Testes de interface |
| Android Lint | Análise estática |
| Detekt | Qualidade do código |
| GitHub Actions | Integração contínua |

Não utilize Flutter, React Native, WebView como interface principal, Firebase, Supabase ou serviços que exijam um backend próprio.

Priorize bibliotecas gratuitas, maduras, leves e de código aberto.

Verifique a compatibilidade das licenças antes de adicionar dependências.

## 6. Arquitetura

Utilize arquitetura modular, MVVM e princípios SOLID, evitando complexidade desnecessária.

Separe:

- Apresentação.
- Domínio.
- Persistência.
- Infraestrutura.
- Serviços externos.
- Serviços de localização.
- Serviços de mapas.
- Sistema de notificações.
- Sistema de backup.

Estruture o projeto aproximadamente da seguinte maneira:

```text
freeroots/
├── app/
├── core/
│   ├── model/
│   ├── database/
│   ├── domain/
│   ├── location/
│   ├── maps/
│   ├── routing/
│   ├── storage/
│   ├── notifications/
│   ├── network/
│   ├── localization/
│   ├── security/
│   ├── testing/
│   └── ui/
├── feature/
│   ├── onboarding/
│   ├── dashboard/
│   ├── planting/
│   ├── trees/
│   ├── field-journal/
│   ├── species/
│   ├── projects/
│   ├── planting-areas/
│   ├── photos/
│   ├── watering/
│   ├── care/
│   ├── calendar/
│   ├── maps/
│   ├── offline-maps/
│   ├── nearby-trees/
│   ├── compass/
│   ├── route-planner/
│   ├── navigation/
│   ├── statistics/
│   ├── landscape-history/
│   ├── backup/
│   ├── import-export/
│   └── settings/
├── scripts/
├── docs/
├── translations/
├── .github/
│   └── workflows/
├── LICENSE
├── CONTRIBUTING.md
├── PRIVACY.md
├── CHANGELOG.md
├── AGENTS.md
└── README.md
```

Adapte essa estrutura quando necessário para evitar excesso de módulos Gradle.

## 7. Identidade visual e experiência do usuário

Crie uma identidade visual original, inspirada em cadernos de campo botânicos, cartografia, florestas e arborização urbana.

Utilize:

- Verde-floresta.
- Verde-musgo.
- Bege.
- Marrom-terra.
- Tons naturais.
- Ícones vetoriais próprios ou com licenças permissivas.
- Tipografia legível.
- Interfaces limpas.
- Modo claro.
- Modo escuro.
- Tema adaptável às configurações do dispositivo.

Crie um ícone original para o aplicativo, incluindo:

- Ícone adaptativo Android.
- Ícone monocromático.
- Splash screen.
- Recursos necessários para publicação.

Evite interfaces genéricas, excesso de cartões, animações desnecessárias e elementos que prejudiquem a utilização em campo.

Considere que o usuário poderá utilizar o aplicativo sob luz solar intensa, com uma única mão, durante caminhadas ou enquanto estiver carregando equipamentos.

A interface deverá ser funcional em celulares pequenos, celulares grandes e tablets.

## 8. Navegação principal

Organize a navegação principal em cinco seções:

1. Início.
2. Árvores.
3. Mapa.
4. Rotas.
5. Agenda.

Disponibilize funcionalidades complementares por menus secundários:

- Diário de campo.
- Meus projetos.
- Áreas de plantio.
- Espécies.
- Estatísticas.
- Evolução fotográfica.
- Backup.
- Importação e exportação.
- Configurações.
- Ajuda.
- Sobre o aplicativo.

## 9. Tela inicial

Implemente um painel com:

- Quantidade total de árvores plantadas.
- Quantidade de árvores vivas.
- Taxa de sobrevivência.
- Regas pendentes.
- Manutenções atrasadas.
- Próximos compromissos.
- Plantios recentes.
- Árvores próximas.
- Projetos ativos.
- Acesso rápido a novo plantio.
- Acesso rápido a uma rota de manutenção.
- Indicador de último backup.

Os dados devem ser calculados a partir do banco de dados real.

Não utilize dados fictícios na versão de produção.

Disponibilize um projeto demonstrativo opcional, claramente identificado, que possa ser removido integralmente.

## 10. Cadastro de árvores

Cada árvore deverá possuir um UUID permanente.

Permita cadastrar:

- Nome ou identificação personalizada.
- Número sequencial de plantio.
- Nome popular.
- Nome científico.
- Espécie desconhecida.
- Data do plantio.
- Data aproximada do plantio, quando a data exata for desconhecida.
- Altura inicial.
- Diâmetro inicial.
- Origem da muda.
- Latitude.
- Longitude.
- Altitude, quando disponível.
- Precisão do GPS.
- Referência física do local.
- Endereço opcional.
- Projeto.
- Área de plantio.
- Fotografias.
- Observações.
- Tipo de solo.
- Condições de luminosidade.
- Estado de saúde.
- Frequência de rega.
- Quantidade de água.
- Próxima manutenção.
- Etiquetas personalizadas.

Somente os campos estritamente necessários devem ser obrigatórios.

Permita salvar um plantio mesmo quando o GPS estiver indisponível e adicionar a localização posteriormente.

Permita corrigir a posição manualmente no mapa.

Implemente busca, filtros, ordenação, seleção múltipla, edição e arquivamento.

## 11. Plantio rápido e em lote

Implemente três modalidades:

### Plantio individual

Cadastro de uma única árvore.

### Plantio em sequência

Permita configurar informações comuns uma única vez e cadastrar diversas árvores rapidamente.

A cada novo plantio, o usuário poderá capturar uma nova coordenada GPS e uma fotografia.

### Plantio por área

Permita registrar grupos de mudas dentro de uma área geográfica delimitada.

Suporte:

- Pontos.
- Polígonos.
- Quantidades de mudas.
- Espécies.
- Datas.
- Fotografias coletivas.
- Estimativas de sobrevivência.

Não invente coordenadas individuais para árvores cadastradas coletivamente.

Permita individualizar uma árvore posteriormente, mantendo a relação com o plantio original.

## 12. Diário de campo

O diário de campo será o núcleo conceitual do aplicativo.

Cada árvore deverá possuir uma linha do tempo cronológica.

Implemente eventos de:

- Plantio.
- Rega.
- Adubação.
- Poda.
- Medição.
- Inspeção.
- Fotografias.
- Floração.
- Frutificação.
- Germinação.
- Instalação de proteção.
- Remoção de proteção.
- Controle de pragas.
- Observação de biodiversidade.
- Danos.
- Transplante.
- Mudança de localização.
- Replantio.
- Morte.
- Remoção.
- Anotações livres.

Cada evento poderá conter:

- Data e horário.
- Observações.
- Fotografias.
- Áudio opcional.
- Medições.
- Quantidades.
- Localização opcional.
- Identificação da árvore ou área.

Preserve o histórico de acontecimentos.

Não substitua as medições anteriores ao adicionar novas medições.

Permita corrigir registros incorretos de forma explícita.

Disponibilize uma visualização de diário geral, por projeto, por área e por árvore.

## 13. Fotografias e evolução ambiental

Implemente:

- Captura por câmera.
- Importação da galeria.
- Fotografias múltiplas.
- Miniaturas.
- Compressão configurável.
- Armazenamento local organizado.
- Visualização em tela cheia.
- Linha do tempo fotográfica.
- Comparação lado a lado.
- Comparação antes e depois com controle deslizante.
- Fotografias de crescimento.
- Fotografias de manutenção.
- Fotografias de paisagens.
- Pontos fotográficos fixos.
- Lembretes para repetir fotografias.

Não armazene fotografias como BLOBs no SQLite.

Utilize arquivos locais com referências no banco de dados.

Remova metadados sensíveis das fotografias exportadas quando solicitado pelo usuário.

Garanta a consistência entre arquivos e banco de dados.

## 14. Localização GPS

Implemente obtenção de localização por GPS utilizando recursos nativos do Android.

O GPS deverá funcionar sem internet quando o hardware e as condições de recepção permitirem.

Implemente:

- Captura da posição atual.
- Indicador de precisão.
- Tempo da última atualização.
- Captura manual.
- Ajuste manual no mapa.
- Coordenadas em formato decimal.
- Exibição da altitude quando disponível.
- Tratamento de localização desativada.
- Tratamento de permissões negadas.
- Tratamento de sinais imprecisos.

Não exija localização permanente em segundo plano para o funcionamento básico.

Utilize apenas as permissões estritamente necessárias.

## 15. Mapas mundiais

Utilize MapLibre Native como biblioteca preferencial.

Avalie OpenFreeMap como provedor inicial de tiles vetoriais.

Antes da integração, consulte a documentação e as condições atuais de utilização do fornecedor.

Confirme:

- Cobertura mundial.
- Utilização comercial.
- Atribuição obrigatória.
- Disponibilidade de tiles.
- Política de cache.
- Permissão de download offline.
- Limites de utilização.
- Licença dos dados cartográficos.
- Existência de restrições para aplicativos distribuídos mundialmente.

Não utilize os servidores públicos padrão de tiles do OpenStreetMap para downloads em massa ou uso contrário às suas políticas.

Crie abstrações:

```kotlin
interface MapProvider
interface OfflineMapProvider
interface RoutingProvider
interface GeocodingProvider
```

Os fornecedores deverão ser substituíveis sem alterar o domínio do aplicativo.

Implemente:

- Mapa mundial.
- Zoom.
- Rotação.
- Localização atual.
- Marcadores de árvores.
- Marcadores por estado de saúde.
- Marcadores de manutenção pendente.
- Agrupamento de marcadores.
- Seleção de árvores.
- Filtros.
- Áreas de plantio.
- Polígonos.
- Estilos claro e escuro.
- Legendas.
- Exibição de rotas.
- Atribuições cartográficas.

Não envie o inventário completo de árvores para o fornecedor de mapas.

Documente as informações que podem ser inferidas pelas solicitações de tiles.

## 16. Mapas offline

Implemente mapas offline somente por meio de fontes e mecanismos que permitam essa utilização.

Permita:

- Selecionar uma região.
- Selecionar níveis de zoom.
- Estimar tamanho do download.
- Visualizar progresso.
- Cancelar downloads.
- Gerenciar regiões armazenadas.
- Excluir regiões.
- Atualizar mapas.
- Importar formatos cartográficos offline compatíveis.

Respeite os limites de armazenamento e as condições dos fornecedores.

Avalie formatos como MBTiles e PMTiles, conforme a compatibilidade técnica e jurídica.

Quando não houver mapas disponíveis, continue exibindo as coordenadas, a distância, a direção e os registros locais.

Nunca torne o mapa obrigatório para cadastrar ou cuidar de uma árvore.

## 17. Plantios próximos

Utilize a posição atual do usuário para localizar árvores armazenadas no dispositivo.

Permita configurar raios de busca, incluindo:

- 100 metros.
- 250 metros.
- 500 metros.
- 1 quilômetro.
- 2 quilômetros.
- 5 quilômetros.
- 10 quilômetros.
- Distância personalizada.

Calcule a distância geográfica utilizando Haversine ou método equivalente.

Ordene os resultados por proximidade.

Permita filtrar por:

- Necessidade de rega.
- Manutenção atrasada.
- Espécie.
- Projeto.
- Área.
- Estado de saúde.
- Data da última visita.

Diferencie claramente distância em linha reta de distância real por ruas e caminhos.

Utilize consultas espaciais eficientes, índices adequados e carregamento paginado.

## 18. Bússola e localização de mudas

Implemente uma ferramenta de navegação direta até uma árvore.

Exiba:

- Distância em metros.
- Direção.
- Azimute.
- Posição relativa.
- Precisão do GPS.
- Nome da árvore.
- Fotografia.
- Referências físicas.

Utilize sensores nativos do dispositivo.

Trate dispositivos sem magnetômetro.

Informe limitações de precisão.

A bússola deverá continuar funcionando independentemente da disponibilidade de mapas.

## 19. Planejamento de rotas

Implemente rotas individuais e rotas com múltiplas paradas.

Permita utilizar como origem:

- Localização atual.
- Ponto selecionado no mapa.
- Localização salva.

Permita selecionar:

- Uma árvore.
- Todas as árvores próximas.
- Árvores com regas pendentes.
- Árvores com manutenções atrasadas.
- Árvores de um projeto.
- Árvores de uma área.
- Árvores selecionadas manualmente.

Modos de deslocamento:

- A pé.
- Bicicleta.
- Automóvel.

Estratégias:

- Menor percurso estimado.
- Prioridade de manutenção.
- Ordem personalizada.
- Retorno ao ponto de origem.
- Finalização na última árvore.

Implemente algoritmos de otimização local, como Nearest Neighbor e 2-opt.

Quando houver dados de roteamento disponíveis, utilize os custos reais de deslocamento para otimizar o percurso.

Avalie motores de roteamento offline, como BRouter, verificando licença, integração, tamanho dos dados e compatibilidade Android.

Avalie serviços externos gratuitos de roteamento apenas quando suas condições permitirem a utilização pretendida.

Não utilize servidores públicos de demonstração como dependência obrigatória de produção.

Implemente alternativas:

1. Roteamento offline, quando disponível.
2. Roteamento online opcional.
3. Abertura de aplicativos externos de navegação.
4. Orientação por bússola e distância em linha reta.

Não apresente linhas retas como se fossem rotas reais por ruas.

## 20. Modo de manutenção em campo

Durante uma rota ativa, permita:

- Visualizar a próxima árvore.
- Visualizar a posição atual.
- Identificar aproximação do plantio.
- Registrar chegada.
- Registrar rega.
- Adicionar fotografias.
- Registrar medições.
- Atualizar estado de saúde.
- Adicionar anotações.
- Pular uma parada.
- Adiar uma visita.
- Pausar o percurso.
- Retomar o percurso.
- Encerrar o percurso.

A detecção de proximidade deverá considerar a precisão do GPS.

Não registre automaticamente uma rega apenas porque o usuário se aproximou de uma árvore.

A conclusão de uma manutenção deverá depender de confirmação.

Calcule:

- Distância total estimada.
- Tempo de deslocamento.
- Tempo estimado de manutenção.
- Quantidade de árvores.
- Volume total de água configurado.

Permita cadastrar pontos de abastecimento de água.

Permita informar a capacidade de transporte de água para auxiliar no planejamento.

## 21. Sistema de rega

Cada árvore ou grupo poderá possuir uma configuração independente.

Permita:

- Rega diária.
- Rega a cada N dias.
- Rega semanal.
- Dias específicos da semana.
- Frequência personalizada.
- Horário preferencial.
- Quantidade de água.
- Data de início.
- Data de encerramento.
- Suspensão temporária.
- Lembretes antecipados.
- Reagendamento.

Implemente notificações locais.

Ao registrar uma rega, atualize o histórico e recalcule a próxima manutenção conforme a regra configurada.

Trate:

- Reinicialização do dispositivo.
- Mudanças de fuso horário.
- Mudanças de horário.
- Restrições de economia de bateria.
- Permissões de notificações.
- Atualização do aplicativo.
- Restauração de backup.

Não exija alarmes exatos quando notificações aproximadas forem suficientes.

Não invente recomendações universais de rega.

O usuário deverá controlar a frequência e o volume de água.

Permita registrar chuva como evento manual e ajustar o planejamento.

## 22. Agenda ambiental

Implemente uma agenda de atividades.

Suporte:

- Regas.
- Podas.
- Inspeções.
- Adubação.
- Fotografias periódicas.
- Medições de crescimento.
- Avaliações de saúde.
- Atividades personalizadas.

Visualizações:

- Hoje.
- Próximos dias.
- Semana.
- Mês.
- Atrasadas.
- Concluídas.

Permita gerar rotas diretamente a partir das atividades pendentes.

## 23. Projetos e áreas de plantio

Permita organizar os registros hierarquicamente.

Exemplo:

```text
Projeto de arborização
├── Praça central
│   ├── Área norte
│   └── Área sul
├── Ruas do bairro
└── Recuperação ambiental
```

Cada projeto poderá possuir:

- Nome.
- Descrição.
- Data de início.
- Fotografias.
- Áreas.
- Objetivos.
- Árvores.
- Histórico.
- Estatísticas.
- Agenda.
- Rotas.
- Etiquetas.

Não exija a criação de um projeto para cadastrar árvores.

## 24. Catálogo mundial de espécies

Não limite o catálogo a espécies brasileiras.

Utilize nomes científicos como identificadores taxonômicos.

Permita:

- Nomes populares em diferentes idiomas.
- Sinônimos.
- Família botânica.
- Gênero.
- Espécie.
- Origem geográfica.
- Cadastro manual.
- Espécie desconhecida.
- Identificação posterior.

Avalie bases abertas como:

- GBIF.
- Catalogue of Life.
- Wikidata.

Verifique a licença dos dados utilizados.

Implemente pesquisas online opcionais e cache local dos resultados.

Não exija internet para cadastrar espécies.

Evite incorporar bancos de dados excessivamente grandes ao APK.

Quando houver informações sobre espécies invasoras ou nativas, indique a região geográfica à qual essas informações se aplicam.

Não apresente classificações ecológicas regionais como universais.

## 25. Estatísticas

Implemente estatísticas calculadas a partir dos dados reais:

- Total de árvores plantadas.
- Total de mudas por área.
- Árvores vivas.
- Árvores mortas.
- Árvores removidas.
- Árvores não localizadas.
- Árvores com estado desconhecido.
- Taxa de sobrevivência.
- Espécies diferentes.
- Plantios por mês e ano.
- Regas realizadas.
- Volume de água registrado.
- Manutenções realizadas.
- Crescimento por árvore.
- Crescimento por espécie.
- Evolução dos projetos.
- Tempo dedicado aos cuidados.
- Distribuição geográfica.

Diferencie dados confirmados de dados estimados.

Não inclua registros de estado desconhecido automaticamente como árvores mortas ou vivas.

Não invente estimativas de captura de carbono.

Apresente gráficos acessíveis e alternativas textuais.

## 26. Backup e restauração

Não implemente servidor de backup próprio.

Utilize Storage Access Framework e mecanismos nativos do Android.

Permita salvar backups em:

- Armazenamento local.
- Cartão SD.
- Google Drive, quando disponibilizado pelo provedor de documentos instalado.
- OneDrive, quando disponível.
- Outros provedores compatíveis.

Disponibilize backups em formato versionado e documentado.

Estrutura sugerida:

```text
freeroots-backup.zip
├── manifest.json
├── database/
├── photos/
├── audio/
├── settings/
└── checksums.json
```

Implemente:

- Backup completo.
- Backup sem fotografias.
- Backup criptografado opcional.
- Verificação de integridade.
- Identificação da versão do formato.
- Restauração.
- Mesclagem de registros.
- Prevenção de duplicidades.
- Tratamento de conflitos.
- Migrações.
- Lembretes para realizar backup.

Utilize criptografia autenticada por bibliotecas confiáveis. Não implemente algoritmos criptográficos próprios.

Proteja a importação contra ZIP Slip, arquivos maliciosos, arquivos excessivamente grandes e bancos de dados inválidos.

Nunca sobrescreva dados existentes silenciosamente.

Desative o envio automático de dados do inventário para serviços de backup do sistema.

O backup em nuvem deverá ser uma escolha explícita do usuário.

## 27. Importação e exportação

Implemente formatos abertos:

- JSON.
- CSV.
- GeoJSON.
- KML.
- GPX.
- ZIP.

Permita exportar:

- Árvore individual.
- Grupo de árvores.
- Projeto.
- Área de plantio.
- Diário de campo.
- Inventário completo.
- Rotas.
- Medições.
- Estatísticas.

Permita incluir ou excluir:

- Coordenadas geográficas.
- Fotografias.
- Anotações.
- Metadados sensíveis.

Garanta compatibilidade com ferramentas como QGIS e aplicativos de navegação compatíveis.

Documente os esquemas dos formatos exportados.

Implemente compartilhamento por meio dos mecanismos nativos do Android.

## 28. Internacionalização mundial

A internacionalização é uma exigência central, e não uma funcionalidade opcional.

O aplicativo deverá ser publicado mundialmente.

Nenhum texto visível deverá estar diretamente escrito no código Kotlin ou nos layouts.

Utilize os recursos nativos de localização do Android.

Implemente:

- Strings localizadas.
- Plurais.
- Formatação de números.
- Formatação de datas.
- Formatação de horários.
- Separadores decimais.
- Unidades localizadas.
- Direção de escrita RTL.
- Fontes compatíveis com diferentes alfabetos.
- Seleção automática pelo idioma do dispositivo.
- Seleção manual de idioma.
- Inglês como fallback.
- Tradução das notificações.
- Tradução das mensagens de erro.
- Tradução das telas de ajuda.
- Tradução das configurações.
- Tradução das informações de acessibilidade.

Suporte inicialmente, no mínimo, os seguintes idiomas:

### Europa

- Inglês.
- Português do Brasil.
- Português de Portugal.
- Espanhol.
- Francês.
- Alemão.
- Italiano.
- Holandês.
- Sueco.
- Dinamarquês.
- Norueguês.
- Finlandês.
- Islandês.
- Polonês.
- Tcheco.
- Eslovaco.
- Húngaro.
- Romeno.
- Búlgaro.
- Grego.
- Croata.
- Sérvio.
- Esloveno.
- Ucraniano.
- Russo.
- Estoniano.
- Letão.
- Lituano.
- Catalão.
- Basco.
- Galego.
- Irlandês.
- Galês.
- Albanês.
- Macedônio.

### Ásia

- Chinês simplificado.
- Chinês tradicional.
- Japonês.
- Coreano.
- Hindi.
- Bengali.
- Urdu.
- Punjabi.
- Gujarati.
- Marathi.
- Tamil.
- Telugu.
- Kannada.
- Malayalam.
- Nepalês.
- Sinhala.
- Tailandês.
- Vietnamita.
- Indonésio.
- Malaio.
- Filipino.
- Khmer.
- Laosiano.
- Birmanês.
- Mongol.

### Oriente Médio e Ásia Central

- Árabe.
- Hebraico.
- Persa.
- Turco.
- Curdo.
- Azerbaijano.
- Georgiano.
- Armênio.
- Cazaque.
- Uzbeque.
- Quirguiz.

### África

- Suaíli.
- Amárico.
- Africâner.
- Zulu.
- Xhosa.
- Somali.
- Hausa.
- Iorubá.
- Igbo.

### Outros idiomas

- Esperanto.
- Crioulo haitiano.
- Maori.

Utilize códigos BCP 47 e qualificadores Android adequados.

Estruture o projeto para permitir adicionar novos idiomas sem alterações na lógica do aplicativo.

Gere traduções iniciais de todos os recursos utilizando ferramentas disponíveis durante o desenvolvimento.

As traduções deverão estar incorporadas ao aplicativo e funcionar offline.

Não utilize APIs pagas de tradução em tempo de execução.

Identifique traduções geradas automaticamente que ainda não passaram por revisão humana.

Crie um glossário terminológico relacionado a arborização, botânica, manutenção, geolocalização e recuperação ambiental.

Implemente scripts que verifiquem:

- Strings ausentes.
- Placeholders incompatíveis.
- Plurais inválidos.
- Recursos duplicados.
- XML inválido.
- Traduções incompletas.
- Texto não internacionalizado.
- Problemas de RTL.

Gere um relatório de cobertura por idioma.

Busque 100% de cobertura dos recursos nos idiomas declarados como completos.

Não declare idiomas como revisados profissionalmente quando isso não tiver ocorrido.

## 29. Unidades e diferenças regionais

Suporte:

- Metros e centímetros.
- Pés e polegadas.
- Quilômetros e milhas.
- Litros.
- Galões americanos.
- Galões imperiais.
- Quilogramas.
- Libras.
- Celsius.
- Fahrenheit.

Armazene internamente as grandezas em unidades padronizadas.

Realize conversões apenas na apresentação e entrada dos dados.

Considere diferentes hemisférios, estações climáticas, fusos horários e configurações regionais.

## 30. Banco de dados

Utilize Room e SQLite com migrações versionadas.

Entidades sugeridas:

```text
Tree
Species
SpeciesTranslation
Project
PlantingArea
PlantingBatch
TreePhoto
LandscapePhoto
AudioNote
CareEvent
FieldNote
WateringSchedule
Reminder
GrowthMeasurement
HealthAssessment
Route
RouteStop
WaterSupplyPoint
Tag
TreeTag
AppSettings
BackupMetadata
```

Implemente:

- Chaves estrangeiras.
- Índices.
- UUIDs.
- Transações.
- Integridade referencial.
- Migrações.
- Consultas espaciais eficientes.
- Paginação.
- Consultas reativas.
- Controle de registros arquivados.

Não utilize destructive migrations em produção.

Garanta que atualizações do aplicativo preservem os dados.

Documente o modelo de dados.

## 31. Escalabilidade e desempenho

Utilize a trajetória de plantadores que cuidam de dezenas de milhares de árvores como referência de escala.

Defina como metas de engenharia:

- 100.000 registros de árvores.
- 1.000.000 de eventos de manutenção.
- Dezenas de milhares de fotografias.
- Histórico de várias décadas.
- Centenas de projetos e áreas.

Implemente:

- Lazy loading.
- Paginação.
- Agrupamento de marcadores.
- Miniaturas de fotografias.
- Cache controlado.
- Operações de disco em threads apropriadas.
- Consultas indexadas.
- Processamento em lote.
- Controle de memória.

Crie geradores de dados sintéticos para testes de carga.

Execute benchmarks e documente resultados reais.

Não apresente metas de desempenho como resultados comprovados sem medições.

## 32. Segurança e privacidade

Implemente:

- Armazenamento privado por padrão.
- Permissões mínimas.
- Comunicação externa por HTTPS.
- Proteção de arquivos.
- Validação das importações.
- Criptografia opcional de backups.
- Tratamento seguro de dados.
- Ausência de credenciais hardcoded.
- Ausência de rastreadores.
- Ausência de telemetria obrigatória.
- Exclusão completa de dados locais.
- Controle sobre compartilhamento de coordenadas.

Não envie fotografias, localização ou registros de plantio para terceiros automaticamente.

Solicitações externas de mapas, pesquisa de espécies e roteamento deverão ser limitadas ao necessário.

Disponibilize um modo sem conexão externa.

Crie uma política de privacidade completa e coerente com o comportamento real do aplicativo.

Documente as permissões utilizadas e suas finalidades.

## 33. Acessibilidade

Implemente:

- Compatibilidade com TalkBack.
- Descrições de conteúdo.
- Contraste adequado.
- Tamanhos de fonte ajustáveis.
- Áreas de toque adequadas.
- Navegação acessível.
- Suporte a idiomas RTL.
- Mensagens de erro compreensíveis.
- Indicadores que não dependam exclusivamente de cores.
- Alternativa textual aos mapas.
- Alternativa textual aos gráficos.
- Compatibilidade com ampliação de fonte.

Teste a interface com diferentes tamanhos de tela e configurações de acessibilidade.

## 34. Responsabilidade ambiental

Inclua uma seção educativa breve, localizada para diferentes idiomas, abordando:

- Importância da manutenção após o plantio.
- Preferência por espécies adequadas ao ecossistema local.
- Cuidados com espécies invasoras.
- Respeito à infraestrutura urbana.
- Respeito às propriedades e áreas protegidas.
- Plantio responsável.
- Necessidade de verificar autorizações e regras locais.
- Preservação da biodiversidade.
- Uso responsável da água.

Evite recomendações ambientais universais que desconsiderem o contexto regional.

## 35. Testes automatizados

Implemente e execute testes reais.

### Testes unitários

- Cadastro de árvores.
- Validação de coordenadas.
- Cálculo de distâncias.
- Azimute.
- Conversões de unidades.
- Regras de rega.
- Reagendamento.
- Estatísticas.
- Otimização de rotas.
- Importação.
- Exportação.
- Detecção de duplicidades.
- Internacionalização.
- Validação de arquivos.

### Testes de integração

- Room.
- Migrações.
- Repositórios.
- Armazenamento de fotografias.
- Backup.
- Restauração.
- Notificações.
- Mapas.
- Roteamento.
- Serviços externos.
- Permissões Android.

### Testes de interface

- Primeiro acesso.
- Cadastro de árvore.
- Plantio em lote.
- Edição.
- Captura de localização.
- Registro de rega.
- Diário de campo.
- Busca de árvores próximas.
- Planejamento de rota.
- Alteração de idioma.
- Modo escuro.
- Backup.
- Restauração.
- Exclusão de registros.

### Testes de condições adversas

- Sem internet.
- Modo avião.
- GPS desativado.
- GPS impreciso.
- Permissões negadas.
- Pouco armazenamento.
- Servidor de tiles indisponível.
- Serviço de roteamento indisponível.
- Backup corrompido.
- Arquivo incompatível.
- Reinicialização do dispositivo.
- Encerramento do processo.
- Mudança de idioma.
- Mudança de fuso horário.
- Atualização do aplicativo.

### Testes internacionais

Execute testes de interface em idiomas que representem diferentes alfabetos, comprimentos de texto e direções de escrita, incluindo:

- Inglês.
- Português.
- Alemão.
- Sueco.
- Dinamarquês.
- Árabe.
- Hebraico.
- Hindi.
- Japonês.
- Chinês.
- Russo.
- Tailandês.

Utilize pseudolocalização Android para identificar problemas adicionais.

Busque cobertura mínima de 80% nas regras críticas de domínio, documentando a cobertura efetivamente atingida.

## 36. Integração contínua

Configure GitHub Actions para executar:

- Build.
- Testes unitários.
- Android Lint.
- Detekt.
- Validação de traduções.
- Verificação de dependências.
- Análise de vulnerabilidades.
- Testes instrumentados quando o ambiente permitir.
- Geração de APK.
- Geração de AAB.
- Publicação dos artefatos no workflow.

Adicione:

- Gradle Wrapper.
- Dependências com versões fixadas.
- Cache de dependências.
- Verificação de integridade.
- Relatórios de testes.
- Relatórios de cobertura.
- SBOM.
- Avisos de licenças de terceiros.

Não publique automaticamente em lojas de aplicativos.

## 37. Documentação obrigatória

Produza:

```text
README.md
README.pt-BR.md
AGENTS.md
CONTRIBUTING.md
CHANGELOG.md
PRIVACY.md
LICENSE
docs/ARCHITECTURE.md
docs/DATABASE.md
docs/INSTALLATION.md
docs/BUILD.md
docs/TESTING.md
docs/LOCALIZATION.md
docs/TRANSLATION_STATUS.md
docs/MAPS.md
docs/ROUTING.md
docs/BACKUP_FORMAT.md
docs/SECURITY.md
docs/PERFORMANCE.md
docs/ACCESSIBILITY.md
docs/RELEASE.md
docs/THIRD_PARTY_SERVICES.md
docs/KNOWN_LIMITATIONS.md
docs/USER_GUIDE.md
```

O README principal deverá estar em inglês, considerando a distribuição internacional.

Documente decisões arquiteturais relevantes utilizando ADRs.

Inclua instruções para futuros colaboradores adicionarem funcionalidades e novos idiomas.

## 38. Preparação para distribuição internacional

Prepare o projeto para distribuição em:

- Google Play.
- F-Droid.
- GitHub Releases.

Verifique os requisitos de cada plataforma.

Não presuma que todas as dependências serão aceitas no F-Droid.

Crie variantes de build quando necessário para remover componentes incompatíveis com determinadas plataformas.

Prepare:

- Nome do aplicativo.
- Descrição curta.
- Descrição completa.
- Descrições localizadas.
- Ícones.
- Capturas reais da interface.
- Recursos gráficos para as lojas.
- Política de privacidade.
- Informações de segurança de dados.
- Lista de permissões.
- Notas de lançamento.
- Instruções de assinatura.
- Versionamento semântico.

Verifique a disponibilidade do nome FreeRoots e do identificador de pacote antes de considerá-los definitivos.

Não registre contas, compre serviços ou publique o aplicativo sem autorização.

Não versione keystores, senhas ou credenciais.

## 39. Fluxo obrigatório de execução

Execute o trabalho nesta ordem:

1. Inspecione o ambiente.
2. Instale as dependências ausentes.
3. Analise o diretório existente.
4. Crie o plano técnico.
5. Registre as decisões arquiteturais.
6. Configure o projeto Android.
7. Configure o banco de dados.
8. Desenvolva o design system.
9. Implemente o cadastro de árvores.
10. Implemente o diário de campo.
11. Implemente fotografias.
12. Implemente GPS.
13. Implemente mapas.
14. Implemente busca de plantios próximos.
15. Implemente bússola.
16. Implemente planejamento de rotas.
17. Implemente manutenção em campo.
18. Implemente notificações.
19. Implemente a agenda.
20. Implemente projetos e áreas.
21. Implemente catálogo de espécies.
22. Implemente estatísticas.
23. Implemente backup e restauração.
24. Implemente importação e exportação.
25. Complete a internacionalização.
26. Implemente testes.
27. Execute o aplicativo em emulador ou dispositivo.
28. Inspecione visualmente as telas.
29. Corrija problemas de interface.
30. Execute análise estática.
31. Execute testes de carga.
32. Corrija falhas.
33. Repita os testes.
34. Gere documentação.
35. Gere os artefatos finais.

Mantenha um arquivo de progresso atualizado:

```text
docs/IMPLEMENTATION_STATUS.md
```

Registre cada funcionalidade como:

- Pendente.
- Em desenvolvimento.
- Implementada.
- Testada.
- Bloqueada.

Não encerre o trabalho apenas porque o aplicativo compilou.

Continue enquanto houver tarefas realizáveis dentro do ambiente disponível.

Não deixe TODOs críticos, botões sem funcionamento, dados simulados em produção ou funcionalidades anunciadas sem implementação.

## 40. Validação final

Execute os comandos apropriados, incluindo, quando configurados:

```bash
./gradlew clean
./gradlew assembleDebug
./gradlew test
./gradlew lint
./gradlew detekt
./gradlew connectedAndroidTest
./gradlew assembleRelease
./gradlew bundleRelease
```

Instale o APK em um emulador ou dispositivo disponível.

Verifique:

- Inicialização sem erros.
- Navegação completa.
- Persistência dos dados.
- Funcionamento offline.
- Captura de fotografias.
- Localização GPS real ou simulada pelo emulador.
- Lembretes locais.
- Mapas.
- Rotas.
- Backup.
- Restauração.
- Troca de idioma.
- Modo escuro.
- Ausência de crashes nos fluxos testados.

Utilize ADB, Logcat e relatórios automatizados para investigar falhas.

Capture imagens reais das telas para inspecionar problemas de layout.

Não confunda a simulação de GPS no emulador com uma validação em campo.

## 41. Artefatos finais

Entregue, sempre que tecnicamente possível:

```text
dist/
├── freeroots-debug.apk
├── freeroots-release.apk
├── freeroots-release.aab
├── SHA256SUMS
├── screenshots/
├── test-reports/
├── coverage-reports/
├── performance-reports/
├── translation-reports/
├── security-reports/
├── build-report.md
└── release-notes.md
```

Se não houver credenciais de assinatura, entregue APK de teste instalável e artefatos de release sem assinatura, claramente identificados.

Documente como o proprietário deverá realizar a assinatura definitiva.

Não invente artefatos nem declare builds como assinados quando não estiverem.

## 42. Critérios de aceitação

O aplicativo somente deverá ser considerado funcional quando:

- Compilar sem erros.
- Possuir APK instalável.
- Funcionar sem cadastro.
- Não depender de servidor próprio.
- Permitir cadastrar árvores reais.
- Armazenar fotografias localmente.
- Registrar localização GPS.
- Localizar plantios próximos.
- Permitir navegação ou orientação até as árvores.
- Planejar rotas de manutenção.
- Registrar regas e demais cuidados.
- Apresentar diário de campo.
- Preservar o histórico.
- Exibir mapas quando disponíveis.
- Continuar operacional sem internet.
- Realizar backup e restauração.
- Exportar dados em formatos abertos.
- Possuir traduções incorporadas.
- Suportar idiomas RTL.
- Possuir testes automatizados.
- Possuir documentação completa.
- Preservar a privacidade do usuário.
- Não apresentar falhas críticas conhecidas sem documentação.

## 43. Relatório final

Ao concluir, apresente um relatório contendo:

- Resumo do aplicativo.
- Funcionalidades implementadas.
- Arquitetura utilizada.
- Dependências instaladas.
- Versões utilizadas.
- Quantidade de idiomas implementados.
- Cobertura das traduções.
- Traduções que necessitam de revisão.
- Quantidade de testes executados.
- Testes aprovados.
- Testes reprovados.
- Cobertura de código.
- Resultados de desempenho.
- Tamanho dos APKs.
- Tamanho do AAB.
- Permissões utilizadas.
- Licenças.
- Serviços externos utilizados.
- Limitações conhecidas.
- Caminhos dos artefatos finais.
- Instruções para instalação.
- Instruções para publicação.
- Melhorias futuras.

Diferencie claramente funcionalidades implementadas, funcionalidades efetivamente testadas e funcionalidades cuja validação depende de dispositivos físicos, credenciais ou serviços externos.

Não esconda erros, bloqueios ou limitações.

## 44. Diretriz final

O FreeRoots não deverá ser apenas um cadastro de plantas.

Ele deverá funcionar como um caderno de campo digital, um inventário geográfico, um diário ambiental e uma ferramenta de organização dos cuidados necessários para manter árvores vivas durante décadas.

Cada árvore possui uma história. O aplicativo deverá ajudar o usuário a documentá-la, preservá-la e cuidar dela.

Priorize simplicidade, autonomia, privacidade, durabilidade, acessibilidade e alcance internacional.

Inicie agora pela inspeção do ambiente e prossiga com a implementação efetiva do projeto.
