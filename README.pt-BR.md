# FreeRoots

Caderno de campo Android para registrar plantios, fotos, localização, regas e outras atividades de manutenção. Os registros ficam no dispositivo. O aplicativo funciona sem conta e sem servidor próprio.

Instale o APK de teste com `adb install -r dist/freeroots-debug.apk`. O menu oferece diário, projetos, áreas, espécies, estatísticas, backup e configurações. O mapa-base on-line e as consultas externas são opcionais. Para guardar uma cópia em outro local, use **Backup e restauração** e escolha um provedor no seletor do Android.

Consulte o [estado da implementação](docs/IMPLEMENTATION_STATUS.md), as [limitações](docs/KNOWN_LIMITATIONS.md), a [política de privacidade](PRIVACY.md) e as [instruções de build](docs/BUILD.md). A licença é [Apache 2.0](LICENSE). A inspiração conceitual inclui o trabalho do plantador urbano Hélio da Silva. O projeto não usa comercialmente seu nome, imagem ou identidade.

O código está preparado para publicação em [github.com/9kernel/FreeRoots](https://github.com/9kernel/FreeRoots). Cada alteração executa CI. Um commit aprovado na `main` pode ser enviado automaticamente para o teste interno do Google Play após configurar a chave de assinatura e as credenciais da API. Tags de versão publicam APK e AAB assinados no GitHub.
