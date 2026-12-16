# Reconhecimento de fala

A gravação existente usa o microfone somente após ação e permissão do usuário. Os arquivos M4A permanecem locais e fazem parte do backup quando incluídos. Não há serviço remoto de transcrição integrado.

## Alternativas

| Opção | Considerações |
|---|---|
| Android SpeechRecognizer | A disponibilidade local depende da versão, do fabricante, do serviço instalado e do idioma. Em API 31 ou superior, verificar `isOnDeviceRecognitionAvailable` e criar o reconhecedor local. A API genérica pode usar rede e não deve ser ativada silenciosamente. |
| whisper.cpp | Pode executar modelos locais, com custo de armazenamento, RAM e energia. Requer avaliar integração nativa, licença de cada artefato, idioma e latência. |
| Vosk | Reconhecimento local com modelos específicos de idioma. A distribuição de modelos, licenças e suporte de cada idioma exigem avaliação. |

Referências [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [whisper.cpp](https://github.com/ggml-org/whisper.cpp) e [Vosk](https://alphacephei.com/vosk/).

## Contrato e limites

O provedor deve declarar disponibilidade e idiomas antes de iniciar. A interface pode apresentar texto parcial e final, cancelamento e liberação de recursos. O idioma de fala é independente da interface. A transcrição precisa ser revisável antes de salvar. No modo somente transcrição, o áudio temporário deve ser apagado ao concluir ou cancelar. A gravação simultânea depende de uma implementação capaz de compartilhar a entrada de áudio com segurança.

A escolha do motor e a distribuição de modelos permanecem abertas. A existência de uma interface não comprova reconhecimento no aparelho.
