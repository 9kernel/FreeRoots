# Arquitetura da V2

O módulo `core` mantém regras independentes de Android, como geodesia, unidades e recorrência. O módulo `app` contém Room, integrações de hardware, armazenamento privado e telas Views. As operações essenciais funcionam sem rede.

As entidades mantêm UUIDs e histórico de correções. Room é a fonte de verdade para registros e agenda. O armazenamento de mídia precisa compensar falhas entre gravação de arquivos e transações SQLite. Backups e importações devem carregar novos campos com valores padrão compatíveis.

A interface evolui por fluxos específicos que reutilizam componentes e regras existentes. Consultas paginadas e intervalos de tempo limitam o trabalho de leitura. Identificação e reconhecimento de voz terão contratos locais extensíveis, com disponibilidade explícita. Nenhum modelo grande será obrigatório no aplicativo principal.
