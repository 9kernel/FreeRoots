# Localization

Android loads resources by BCP 47 system locale or within-app selection. English is the fallback. The source catalog is `translations/strings.tsv`, with English and Brazilian Portuguese drafts. `translations/locales.txt` records requested locales. Locale XML files and the in-app picker are generated from that list.

Machine translation was generated locally using the Apache 2.0 MADLAD-400 model and CTranslate2. The generated Android XML lives in the repository and travels with the APK. The model is a development tool. Add resources in English and Portuguese, run the generator and translate the new keys in each existing language. Standard Android bidi layout is enabled. Native plural resources and positional placeholders are checked alongside XML and resource parity.

Run `scripts/validate-translations.sh`. The coverage report measures presence of resources and placeholder compatibility. It does not measure translation quality. Human review should use the [terminology glossary](../translations/GLOSSARY.md).
