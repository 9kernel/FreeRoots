# Medições da V2

## Room no emulador

Em 16 de dezembro de 2026, o teste `InventoryScaleTest` passou no emulador `sdk_gphone_x86_64`, API 30. A base temporária em disco contém 100.000 árvores e 1.000.000 de eventos sintéticos. O host executava outros processos e outro emulador durante a medição.

| Consulta | Primeira chamada | Mediana de cinco chamadas aquecidas |
|---|---:|---:|
| Agregado do painel | 273,11 ms | 156,00 ms |
| Primeira página de árvores | 151,69 ms | 203,41 ms |
| Histórico por árvore | 5,14 ms | 2,20 ms |
| Histórico geral | 4,36 ms | 7,13 ms |
| Candidatos espaciais | 17,16 ms | 15,18 ms |

A população levou 29,67 s na última execução. O arquivo SQLite ocupou 262.885.376 bytes sem WAL. As medições incluem despacho Room e leitura dos resultados. O teste usa consultas legadas de listagem e histórico, portanto não mede toda a nova interface nem estabelece latência em aparelhos modestos. Não houve medição de bateria, GPS ou memória de pico em aparelho físico.

Para reproduzir, execute `scripts/test.sh --connected` em um dispositivo compatível. O teste registra a medição no log Android sob a etiqueta `FreeRootsBench`. Veja também [PERFORMANCE.md](PERFORMANCE.md) para medições anteriores em outros dispositivos.

## Modelos botânicos

Nenhuma inferência de modelo foi executada. Veja [MODEL_BENCHMARKS.md](MODEL_BENCHMARKS.md) para o protocolo e os bloqueios.
