# AmperFlow

App Android nativo (Kotlin, sem dependências) que mostra a corrente de carga em mA ao vivo e a saúde da bateria.

## Gerar o APK pelo GitHub (sem Android Studio)

1. Crie um repositório no GitHub e envie todo o conteúdo desta pasta (inclusive a pasta `.github`).
2. Abra a aba **Actions**, rode o fluxo **Gerar APK** (ou espere o push disparar).
3. Ao terminar, baixe o artefato **AmperFlow-apk**, extraia o `app-debug.apk` e instale no celular.
   (Permita "instalar apps desconhecidos" para o navegador/gerenciador de arquivos.)

## Gerar pelo Android Studio

Abra a pasta, deixe sincronizar e use Build > Build APK(s).

## Observações

- Toque no número grande para trocar a unidade lida (auto, µA, mA). Alguns aparelhos informam em mA, a maioria em µA.
- Capacidade de fábrica e ciclos dependem do aparelho/Android 14+; quando não vierem, o app mostra "não informado".
- O app não consegue cortar a carga (isso exige root); ele só mede.
