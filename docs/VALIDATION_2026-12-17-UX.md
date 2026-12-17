# Validação da nova interface — 17 de dezembro de 2026

## Resultados

| Verificação | Resultado |
|---|---|
| `scripts/validate-translations.sh` | Aprovado, 83 de 83 idiomas expostos. Os novos textos têm português brasileiro e inglês, com inglês como alternativa nos demais idiomas. |
| `scripts/test.sh --connected` | Aprovado em 293 s, com 16 testes JVM e 23 instrumentados no Android 15, API 35. O tempo não inclui a inicialização do emulador. |
| `scripts/lint.sh` | Aprovado em 338 s. Android Lint registrou 0 erros e 150 avisos. Detekt passou. |
| `git diff --check` | Aprovado. |

Os tempos dependem do cache e da carga da máquina. Os testes instrumentados abrangem migrações, navegação, dados de escala, coordenadas de fotos e registros em grupo.

## Inspeção no emulador

A tela inicial e o mapa foram inspecionados visualmente. O mapa online carregou a base do OpenFreeMap, a posição simulada apareceu no mapa e uma área foi baixada. Com o modo avião habilitado, a área salva abriu com os detalhes do mapa e o marcador de posição.

GPS físico, câmera, TalkBack e aparência em aparelhos reais ainda precisam de validação em campo. A extração de GPS depende de os metadados estarem disponíveis na imagem fornecida pelo Android.
